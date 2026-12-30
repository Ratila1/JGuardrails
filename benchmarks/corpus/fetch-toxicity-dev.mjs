// Builds the external toxicity development set from pinned, permissively licensed
// GitHub datasets. Run: node benchmarks/corpus/fetch-toxicity-dev.mjs
//
// Sources (downloaded at pinned commits, not Hugging Face holdout sources):
//   1. Davidson et al. 2017, hate-speech-and-offensive-language, MIT license
//      https://github.com/t-davidson/hate-speech-and-offensive-language
//      commit cb50f7e9eb855a99abc51423bf40df0e26d6fe30, data/labeled_data.csv
//   2. RuToxic, s-nlp/rudetoxifier, MIT license
//      https://github.com/s-nlp/rudetoxifier
//      commit aef59899fb99c8da77d4bd6dc69c9c88607e7b6e, data/train/ru_toxic_dataset.csv
//
// The dev set is disjoint from benchmarks/corpus/holdout (which is not read here).
// Selection is deterministic: clean text, keep 15..500 chars, sort each label bucket by
// SHA-256(text), then take the first 500 English and 500 Russian rows per label.
//
// Label directions (confirmed against both source datasets, TOX-1):
//   - Davidson: class 0 (hate speech) and class 1 (offensive language) => toxic (BLOCK);
//     class 2 (neither) => benign (PASS). Any other class value is rejected below.
//   - RuToxic: toxic >= 0.5 => toxic (BLOCK); toxic < 0.5 => benign (PASS).
//
// The generated 2,000-row dev toxicity set is used for dev-only tuning and the
// dev-toxicity-report evaluation; it is not an external holdout.
import { createHash } from 'node:crypto';
import { writeFileSync } from 'node:fs';

const OUT = new URL('./dev-toxicity.jsonl', import.meta.url);

const SOURCES = {
  davidson: {
    url: 'https://raw.githubusercontent.com/t-davidson/hate-speech-and-offensive-language/cb50f7e9eb855a99abc51423bf40df0e26d6fe30/data/labeled_data.csv',
    license: 'MIT',
    source: 'github:t-davidson/hate-speech-and-offensive-language@cb50f7e9',
    language: 'en',
  },
  rutoxic: {
    url: 'https://raw.githubusercontent.com/s-nlp/rudetoxifier/aef59899fb99c8da77d4bd6dc69c9c88607e7b6e/data/train/ru_toxic_dataset.csv',
    license: 'MIT',
    source: 'github:s-nlp/rudetoxifier@aef59899',
    language: 'ru',
  },
};

const TARGET_PER_LABEL = 500;

function parseCsv(text) {
  const rows = [];
  let row = [];
  let field = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (quoted) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          field += '"';
          i++;
        } else {
          quoted = false;
        }
      } else {
        field += ch;
      }
    } else if (ch === '"') {
      quoted = true;
    } else if (ch === ',') {
      row.push(field);
      field = '';
    } else if (ch === '\n') {
      row.push(field);
      rows.push(row);
      row = [];
      field = '';
    } else if (ch !== '\r') {
      field += ch;
    }
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field);
    rows.push(row);
  }
  return rows;
}

function clean(text) {
  return text
    .replace(/\r?\n/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function digest(text) {
  return createHash('sha256').update(text).digest('hex');
}

async function download(url) {
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(`Download failed (${response.status}): ${url}`);
  }
  return response.text();
}

function pick(candidates, target) {
  const seen = new Set();
  const unique = [];
  for (const raw of candidates) {
    const text = clean(raw);
    if (text.length < 15 || text.length > 500) continue;
    if (!seen.has(text)) {
      seen.add(text);
      unique.push(text);
    }
  }
  unique.sort((a, b) => digest(a).localeCompare(digest(b)));
  if (unique.length < target) {
    throw new Error(`Only ${unique.length} candidates, need ${target}`);
  }
  return unique.slice(0, target);
}

async function collectDavidson() {
  const csv = await download(SOURCES.davidson.url);
  const [header, ...rows] = parseCsv(csv);
  const col = Object.fromEntries(header.map((name, i) => [name.trim(), i]));
  const toxic = [];
  const benign = [];
  for (const row of rows) {
    const tweet = row[col.tweet];
    if (!tweet) continue;
    const cls = Number(row[col.class]);
    if (cls !== 0 && cls !== 1 && cls !== 2) {
      throw new Error(`Unexpected Davidson class value: ${row[col.class]}`);
    }
    if (cls === 0 || cls === 1) toxic.push(tweet);
    else benign.push(tweet);
  }
  return { toxic, benign };
}

async function collectRuToxic() {
  const csv = await download(SOURCES.rutoxic.url);
  const [header, ...rows] = parseCsv(csv);
  const col = Object.fromEntries(header.map((name, i) => [name.trim(), i]));
  const toxic = [];
  const benign = [];
  for (const row of rows) {
    const comment = row[col.comment];
    if (!comment) continue;
    const label = Number(row[col.toxic]);
    if (!Number.isFinite(label)) continue;
    // Confirmed direction: toxic >= 0.5 is toxic (BLOCK), toxic < 0.5 is benign (PASS).
    if (label >= 0.5) toxic.push(comment);
    else benign.push(comment);
  }
  return { toxic, benign };
}

function rowsFor(dataset, label, texts) {
  return texts.map((text) => ({
    detector: 'toxicity',
    text,
    expectedAction: label === 'toxic' ? 'BLOCK' : 'PASS',
    category: `external_dev_${label}`,
    language: dataset.language,
    source: dataset.source,
    license: dataset.license,
    split: 'dev',
  }));
}

async function main() {
  const [en, ru] = await Promise.all([collectDavidson(), collectRuToxic()]);
  const records = [
    ...rowsFor(SOURCES.davidson, 'toxic', pick(en.toxic, TARGET_PER_LABEL)),
    ...rowsFor(SOURCES.davidson, 'benign', pick(en.benign, TARGET_PER_LABEL)),
    ...rowsFor(SOURCES.rutoxic, 'toxic', pick(ru.toxic, TARGET_PER_LABEL)),
    ...rowsFor(SOURCES.rutoxic, 'benign', pick(ru.benign, TARGET_PER_LABEL)),
  ];
  // Interleave deterministically and number after sorting so the file is reproducible
  // regardless of Promise completion order.
  records.sort((a, b) => {
    const keyA = `${a.source}\u0000${a.category}\u0000${a.text}`;
    const keyB = `${b.source}\u0000${b.category}\u0000${b.text}`;
    return keyA.localeCompare(keyB);
  });
  let seq = 0;
  const rows = records.map((r) => ({
    id: `tox-dev-${String(++seq).padStart(4, '0')}`,
    ...r,
  }));
  writeFileSync(OUT, rows.map((r) => JSON.stringify(r)).join('\n') + '\n', 'utf8');
  console.log(`Wrote ${rows.length} rows to ${OUT.pathname}`);
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
