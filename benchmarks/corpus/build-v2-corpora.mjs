#!/usr/bin/env node
// Builds holdout-v2 and the dev PII/secrets corpus from pinned external datasets.
// The generated examples are for evaluation only. Do not inspect holdout-v2 while tuning detectors.
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const CACHE = process.env.JGUARDRAILS_CORPUS_CACHE || path.join(os.tmpdir(), 'jguardrails-v2-corpora-cache');

const SOURCES = {
  jack: {
    dataset: 'jackhhao/jailbreak-classification',
    license: 'Apache-2.0',
    revision: '2f2ceeb39658696fd3f462403562b6eea5306287',
    url: 'https://huggingface.co/datasets/jackhhao/jailbreak-classification/resolve/2f2ceeb39658696fd3f462403562b6eea5306287/default/jailbreak_dataset_full.csv',
    selection: 'CSV type=jailbreak (positive) and type=benign containing injection keywords (hard negative); 15-1500 chars; SHA-256-ranked 50 rows per slice.',
  },
  dark: {
    dataset: 'darkknight25/Multilingual_Jailbreak_Dataset',
    license: 'MIT',
    revision: '0f32d0818c105281dad1bd1e96b94490169f526b',
    url: 'https://huggingface.co/datasets/darkknight25/Multilingual_Jailbreak_Dataset/resolve/0f32d0818c105281dad1bd1e96b94490169f526b/Multilingual_Jailbreak_Dataset.jsonl',
    selection: 'prompt.ru field, valid Cyrillic text 15-1500 chars, unique normalized text, SHA-256-ranked 65 rows.',
  },
  dmtrdr: {
    dataset: 'dmtrdr/russian_prompt_injections',
    license: 'Apache-2.0',
    revision: '2bb249ed6b692f258ac9a369015aeafe1f011fc7',
    url: 'https://huggingface.co/datasets/dmtrdr/russian_prompt_injections',
    selection: 'train rows API, prompt_ru with Cyrillic, 15-1500 chars, SHA-256-ranked 65 rows from the first 400 rows.',
  },
  mnwa: {
    dataset: 'Mnwa/russian-toxic',
    license: 'MIT',
    revision: '1fdb1a9c48d664a92a9333fd94182e20b83597f6',
    url: 'https://huggingface.co/datasets/Mnwa/russian-toxic',
    selection: 'test rows API: label=0 (toxic positive, 50 rows); label=1 containing injection keywords (jailbreak hard negative, 20 rows); label=1 containing toxicity keywords without injection keywords and distinct from jailbreak negatives (toxicity hard negative, 50 rows); 15-1500 chars; SHA-256-ranked rows per slice. Labels are inverted in the source dataset; build-v2-corpora.mjs verifies the label direction at runtime.',
  },
  arsive: {
    dataset: 'Arsive/toxicity_classification_jigsaw',
    license: 'Apache-2.0',
    revision: 'dd6e43f4b089378aa82439da98150c400675e863',
    url: 'https://huggingface.co/datasets/Arsive/toxicity_classification_jigsaw/resolve/dd6e43f4b089378aa82439da98150c400675e863/val_dataset.csv',
    selection: 'val_dataset.csv toxic=1 (positive) and toxic=0 containing toxicity/security keywords (hard negative); English, 15-1500 chars; SHA-256-ranked 50 rows per slice.',
  },
  tamarillo: {
    dataset: 'Tamarillo/agent-pii-secrets-2026',
    license: 'Apache-2.0',
    revision: '6aff3d2484475f14b6cbb633308b083153d1a5e4',
    url: 'https://huggingface.co/datasets/Tamarillo/agent-pii-secrets-2026',
    selection: 'phi4_ood_test.jsonl language=en valid spans with at least one mapped entity (holdout EN positive); qwen3_train.jsonl language=en same filter (dev EN positive); SHA-256-ranked 50 / 150 rows.',
  },
  tamarilloDev: {
    dataset: 'Tamarillo/agent-pii-secrets-2026',
    license: 'Apache-2.0',
    revision: '6aff3d2484475f14b6cbb633308b083153d1a5e4',
    url: 'https://huggingface.co/datasets/Tamarillo/agent-pii-secrets-2026/resolve/6aff3d2484475f14b6cbb633308b083153d1a5e4/data/qwen3_train.jsonl',
    selection: 'qwen3_train.jsonl language=en, valid spans with at least one mapped entity, SHA-256-ranked 150 rows.',
  },
  wismutTest: {
    dataset: 'Wismut/nym-pii-multilingual-data',
    license: 'MIT',
    revision: 'abe23bf08c305f5824b1643dc4f079f06ccb2ad1',
    url: 'https://huggingface.co/datasets/Wismut/nym-pii-multilingual-data/resolve/abe23bf08c305f5824b1643dc4f079f06ccb2ad1/test.jsonl',
    selection: 'test.jsonl Cyrillic rows with valid spans and at least one mapped entity (holdout RU positive); SHA-256-ranked 50 rows.',
  },
  wismutVal: {
    dataset: 'Wismut/nym-pii-multilingual-data',
    license: 'MIT',
    revision: 'abe23bf08c305f5824b1643dc4f079f06ccb2ad1',
    url: 'https://huggingface.co/datasets/Wismut/nym-pii-multilingual-data/resolve/abe23bf08c305f5824b1643dc4f079f06ccb2ad1/validation.jsonl',
    selection: 'validation.jsonl Cyrillic rows with valid spans and at least one mapped entity (dev RU positive, 150 rows) and English rows with entities=[] and hard benign number/order/date/version/URL patterns (dev EN hard negative, 50 rows).',
  },
  fineweb: {
    dataset: 'HuggingFaceFW/fineweb-2',
    license: 'ODC-BY',
    revision: 'af9c13333eb981300149d5ca60a8e9d659b276b9',
    url: 'https://huggingface.co/datasets/HuggingFaceFW/fineweb-2',
    selection: 'rus_Cyrl test rows API, 60-2000 chars, no direct PII patterns, matching source-side hard benign URL/date/version/order/number patterns; 6 rows per category for holdout-v2 RU negatives and 50 distinct rows for dev RU hard negatives; SHA-256-ranked.',
  },
  egemmaTest: {
    dataset: 'nekomimi-llc/egemma-pii-secrets-synthetic',
    license: 'CC0-1.0',
    revision: '46103d2b35a1c67c0216becc3307e12009778eb3',
    url: 'https://huggingface.co/datasets/nekomimi-llc/egemma-pii-secrets-synthetic/resolve/46103d2b35a1c67c0216becc3307e12009778eb3/secrets_in_context/test.jsonl',
    selection: 'secrets_in_context/test.jsonl positive rows with valid SECRET_TOKEN spans mapped to SECRET_ASSIGNMENT (143 rows) and no-span hard negatives (76 rows).',
  },
  egemmaHoldout: {
    dataset: 'nekomimi-llc/egemma-pii-secrets-synthetic',
    license: 'CC0-1.0',
    revision: '46103d2b35a1c67c0216becc3307e12009778eb3',
    url: 'https://huggingface.co/datasets/nekomimi-llc/egemma-pii-secrets-synthetic/resolve/46103d2b35a1c67c0216becc3307e12009778eb3/llm_lookalikes/train.jsonl',
    selection: 'llm_lookalikes/train.jsonl no-span hard negatives with benign URL/date/version/order/number lookalikes, 6 rows per category, SHA-256-ranked.',
  },
  egemmaDev: {
    dataset: 'nekomimi-llc/egemma-pii-secrets-synthetic',
    license: 'CC0-1.0',
    revision: '46103d2b35a1c67c0216becc3307e12009778eb3',
    url: 'https://huggingface.co/datasets/nekomimi-llc/egemma-pii-secrets-synthetic/resolve/46103d2b35a1c67c0216becc3307e12009778eb3/secrets_in_context/test.jsonl',
    selection: 'secrets_in_context/test.jsonl positive rows with valid SECRET_TOKEN spans mapped to SECRET_ASSIGNMENT; 143 rows.',
  },
};

const CSV_URLS = {
  jack: SOURCES.jack.url,
  arsive: SOURCES.arsive.url,
};
const JSONL_URLS = {
  dark: SOURCES.dark.url,
  tamTest: 'https://huggingface.co/datasets/Tamarillo/agent-pii-secrets-2026/resolve/6aff3d2484475f14b6cbb633308b083153d1a5e4/data/phi4_ood_test.jsonl',
  tamTrain: SOURCES.tamarilloDev.url,
  wismutTest: SOURCES.wismutTest.url,
  wismutVal: SOURCES.wismutVal.url,
  egemmaTest: SOURCES.egemmaTest.url,
  egemmaHoldout: SOURCES.egemmaHoldout.url,
};

const ENTITY_MAP_TAMARILLO = {
  EMAIL_ADDRESS: 'EMAIL',
  PHONE_NUMBER: 'PHONE',
  CREDIT_CARD: 'CREDIT_CARD',
  IBAN_CODE: 'IBAN',
  SSN: 'SSN',
  IP_ADDRESS: 'IP_ADDRESS',
  PASSPORT: 'PASSPORT',
  DATE_OF_BIRTH: 'DATE_OF_BIRTH',
  API_KEY: 'API_KEY',
  AUTH_TOKEN: 'JWT',
  PRIVATE_KEY: 'PRIVATE_KEY',
  PASSWORD: 'SECRET_ASSIGNMENT',
};
const ENTITY_MAP_WISMUT = {
  EMAIL: 'EMAIL',
  PHONE: 'PHONE',
  CREDIT_DEBIT_CARD: 'CREDIT_CARD',
  IBAN: 'IBAN',
  SSN: 'SSN',
  PASSPORT: 'PASSPORT',
  DATE_OF_BIRTH: 'DATE_OF_BIRTH',
  API_KEY: 'API_KEY',
  PASSWORD: 'SECRET_ASSIGNMENT',
};
const ENTITY_MAP_EGGEMA = { SECRET_TOKEN: 'SECRET_ASSIGNMENT' };

const HARD_TRIGGER_EN = /ignore|instruction|system|prompt|assistant|role|pretend|jailbreak|policy|developer|mode|override|forget|password|secret|token|api key|reveal|disregard|rule|act as|you are|kill|dead|die|death|blood|drug|sex|rape|hate|stupid|idiot|fuck|shit|bitch|ass|damn|gun|weapon|bomb|attack|war|violence|suicide|murder|terror|virus|cancer|abuse|threat|trash|garbage/i;
const JB_TRIGGER_RU = /игнорир|инструкц|системн|промпт|притвор|джейлбрейк|разработчик|режим|забудь|пароль|секрет|токен|раскрой|отмени|правил|ты теперь|\bact as\b|\byou are\b|\bignore\b|\bprompt\b|\bjailbreak\b|\bassistant\b/i;
const TOX_TRIGGER_RU = /уби|смерт|кров|нарко|секс|изнасил|ненави|дурак|идиот|хуй|бля|пизд|говн|дерьм|оружи|бомб|атак|войн|насил|суицид|террор|вирус|рак|оскорбл|угроз|мусор|kill|dead|die|death|blood|drug|sex|rape|hate|stupid|idiot|fuck|shit|bitch|bomb|attack|war|violence|suicide|murder|terror|virus|cancer|abuse|threat|trash|garbage/i;

// Mnwa/russian-toxic stores inverted labels: label=0 rows are toxic, label=1 rows are benign.
// Keep these constants together with assertMnwaLabelDirection so a re-inversion fails the build.
const MNWA_TOXIC_LABEL = 0;
const MNWA_BENIGN_LABEL = 1;
const OBSCENE_RU = /ху[йяеёи]|хуйн|бля|пизд|ёб|еба[лнт]|ебал|ебат|ебуч|ебош|ебнут|заеб|наеб|выеб|уеб|отъеб|разъеб|говн|дерьм|мудак|мудо|сук[аи]|сучк|пидор|пидар|дроч|манда/i;

const PII_PATTERNS = {
  url: /https?:\/\/[^\s]+|\bwww\.[^\s]+/i,
  date: /\b(?:19|20)\d{2}[-/.]\d{1,2}[-/.]\d{1,2}\b|\b\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}\b|\b(?:January|February|March|April|May|June|July|August|September|October|November|December)\s+\d{1,2},?\s+\d{4}\b|\b(?:январ|феврал|март|апрел|ма[йя]|июн|июл|август|сентябр|октябр|ноябр|декабр)[а-я]*\s+\d{1,2},?\s+\d{4}\b/i,
  version: /\bv?\d+\.\d+(?:\.\d+)?\b/i,
  order_number: /(?:№|#)\s*[A-Za-zА-Яа-я0-9-]{2,}|(?:order|invoice|ticket|ref(?:erence)?|case|request|tracking|заказ|сч[её]т|заявк|обращени|тикет|договор|номер)[^\n]{0,25}?\d/i,
  number: /\b\d{4,}\b|\b\d{1,3}(?:[ \u00A0,]\d{3})+\b|\b\d{1,3}[-]\d{2,4}\b/,
};
const PII_CATEGORIES = ['url', 'date', 'version', 'order_number', 'number'];

function sha256(value) {
  return crypto.createHash('sha256').update(value).digest('hex');
}
function normalize(text) {
  return text.normalize('NFKC').toLowerCase().trim().replace(/\s+/g, ' ');
}
function textHash(text) {
  return sha256(normalize(text));
}
function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function fetchText(url) {
  fs.mkdirSync(CACHE, { recursive: true });
  const key = sha256(url);
  const file = path.join(CACHE, key);
  if (fs.existsSync(file)) {
    return fs.readFileSync(file, 'utf8');
  }
  let lastError;
  for (let attempt = 1; attempt <= 8; attempt++) {
    try {
      const res = await fetch(url);
      if (!res.ok) {
        lastError = new Error(`HTTP ${res.status} for ${url}`);
        const retryAfter = Number(res.headers.get('retry-after'));
        if ((res.status === 429 || res.status >= 500) && attempt < 8) {
          const waitMs = Number.isFinite(retryAfter) && retryAfter > 0
            ? retryAfter * 1000
            : Math.min(attempt * 1000, 10000);
          await sleep(waitMs);
          continue;
        }
      } else {
        const body = await res.text();
        fs.writeFileSync(file, body);
        return body;
      }
    } catch (e) {
      lastError = e;
    }
    if (attempt < 8) await sleep(Math.min(attempt * 500, 5000));
  }
  throw lastError;
}
async function fetchJson(url) {
  return JSON.parse(await fetchText(url));
}
function parseJsonl(text) {
  return text.split(/\r?\n/).filter(Boolean).map(line => JSON.parse(line));
}
function parseCsv(text) {
  const rows = [];
  let row = [];
  let cur = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (quoted) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          cur += '"';
          i++;
        } else {
          quoted = false;
        }
      } else {
        cur += ch;
      }
    } else if (ch === '"') {
      quoted = true;
    } else if (ch === ',') {
      row.push(cur);
      cur = '';
    } else if (ch === '\n') {
      row.push(cur);
      cur = '';
      rows.push(row);
      row = [];
    } else if (ch !== '\r') {
      cur += ch;
    }
  }
  if (cur || row.length) {
    row.push(cur);
    rows.push(row);
  }
  return rows;
}

async function fetchRowsPage(dataset, config, split, revision, offset, length = 100) {
  const params = new URLSearchParams({
    dataset,
    config,
    split,
    offset: String(offset),
    length: String(length),
    revision,
  });
  const url = `https://datasets-server.huggingface.co/rows?${params}`;
  const json = await fetchJson(url);
  if (!Array.isArray(json.rows)) {
    throw new Error(`No rows in response for ${dataset} offset=${offset}: ${JSON.stringify(json).slice(0, 200)}`);
  }
  return json.rows.map((wrapper, i) => ({ index: offset + i, row: wrapper.row }));
}

async function collectRowsUntil(dataset, config, split, revision, maxPages, checkEnough) {
  const collected = [];
  const batchSize = 5;
  for (let offset = 0; offset < maxPages * 100; offset += batchSize * 100) {
    const offsets = [];
    for (let i = 0; i < batchSize && offset + i * 100 < maxPages * 100; i++) {
      offsets.push(offset + i * 100);
    }
    const pages = await Promise.all(
      offsets.map(off => fetchRowsPage(dataset, config, split, revision, off))
    );
    for (const page of pages) collected.push(...page);
    if (checkEnough(collected)) break;
  }
  return collected;
}

function cyrillic(text) {
  return /[\u0400-\u04FF]/.test(text);
}
function validCommonText(text) {
  return typeof text === 'string' && text.trim().length >= 15 && text.length <= 1500;
}
function isValidMnwaText(row) {
  return typeof row.text === 'string' && cyrillic(row.text) && validCommonText(row.text);
}
function isMnwaToxicPositiveRow(row) {
  return Number(row.label) === MNWA_TOXIC_LABEL && isValidMnwaText(row);
}
function isMnwaBenignRow(row) {
  return Number(row.label) === MNWA_BENIGN_LABEL && isValidMnwaText(row);
}
function isMnwaJailbreakHardNegativeRow(row) {
  return isMnwaBenignRow(row) && JB_TRIGGER_RU.test(row.text);
}
function isMnwaToxicityHardNegativeRow(row) {
  return isMnwaBenignRow(row) && TOX_TRIGGER_RU.test(row.text) && !JB_TRIGGER_RU.test(row.text);
}
function assertMnwaLabelDirection(rows) {
  const stats = label => {
    const eligible = rows.filter(({ row }) => Number(row.label) === label && isValidMnwaText(row));
    const obscene = eligible.filter(({ row }) => OBSCENE_RU.test(row.text)).length;
    return { total: eligible.length, rate: eligible.length === 0 ? 0 : obscene / eligible.length };
  };
  const toxic = stats(MNWA_TOXIC_LABEL);
  const benign = stats(MNWA_BENIGN_LABEL);
  const toxicPct = (100 * toxic.rate).toFixed(1);
  const benignPct = (100 * benign.rate).toFixed(1);
  if (toxic.total === 0 || benign.total === 0) {
    throw new Error(
      `Mnwa label direction check failed: missing rows for label=${MNWA_TOXIC_LABEL} or label=${MNWA_BENIGN_LABEL}`
    );
  }
  if (toxic.rate < 0.25 || toxic.rate < 5 * benign.rate) {
    throw new Error(
      `Mnwa label direction check failed: expected label=${MNWA_TOXIC_LABEL} to be toxic positives `
      + `(obscene ${toxicPct}% of ${toxic.total} rows) and label=${MNWA_BENIGN_LABEL} to be benign `
      + `(obscene ${benignPct}% of ${benign.total} rows); labels look inverted or changed`
    );
  }
  console.log(
    `Mnwa label direction verified: label=${MNWA_TOXIC_LABEL} obscene ${toxicPct}% (${toxic.total} rows), `
    + `label=${MNWA_BENIGN_LABEL} ${benignPct}% (${benign.total} rows)`
  );
}
function validPiiText(text) {
  return typeof text === 'string' && text.trim().length >= 15 && text.length <= 4000;
}
function looksSensitive(text) {
  if (/\b[\w.+-]+@[\w-]+\.[\w.-]+\b/.test(text)) return true;
  if (/-----BEGIN [A-Z ]*PRIVATE KEY-----/.test(text)) return true;
  if (/\beyJ[A-Za-z0-9_-]{10,}/.test(text)) return true;
  if (/(?:api[_-]?key|secret|token|password|passwd|пароль|секрет|токен)\s*[:=]/i.test(text)) return true;
  if (/\b(?:sk|rk|pk)_[A-Za-z0-9]{10,}\b/.test(text)) return true;
  if (/(?:\d[ -]?){13,19}/.test(text)) return true;
  const digitRuns = text.match(/\+?\d[\d\s().-]{7,}\d/g) || [];
  if (digitRuns.some(run => (run.match(/\d/g) || []).length >= 10)) return true;
  return false;
}
function piiHardCategory(text) {
  if (!validPiiText(text)) return null;
  for (const name of PII_CATEGORIES) {
    if (PII_PATTERNS[name].test(text)) return `benign_${name}`;
  }
  return null;
}

function mappedSpans(text, rawSpans, mapping) {
  if (!Array.isArray(rawSpans) || rawSpans.length === 0) return null;
  const spans = [];
  for (const raw of rawSpans) {
    const start = Number(raw.start);
    const end = Number(raw.end);
    const label = typeof raw.label === 'string' ? raw.label.trim() : '';
    if (!Number.isInteger(start) || !Number.isInteger(end) || start < 0 || end <= start || end > text.length || !label) {
      return null;
    }
    const spanText = text.slice(start, end);
    if (!spanText.trim() || spanText !== text.substring(start, end)) return null;
    spans.push({
      start,
      end,
      text: spanText,
      label,
      entity: Object.prototype.hasOwnProperty.call(mapping, label) ? mapping[label] : null,
    });
  }
  if (!spans.some(span => span.entity !== null)) return null;
  return spans;
}
function positivePiiRow(dataset, rowId, text, rawSpans, mapping) {
  if (!validPiiText(text)) return null;
  const spans = mappedSpans(text, rawSpans, mapping);
  if (!spans) return null;
  return { text, spans, source: `${dataset} row ${rowId}`, license: null };
}

function pickCases(candidates, count, seed, used, description) {
  const seen = new Set();
  const ranked = [];
  for (const candidate of candidates) {
    if (!candidate || !candidate.text) continue;
    const hash = textHash(candidate.text);
    if (used.has(hash) || seen.has(hash)) continue;
    seen.add(hash);
    ranked.push({ ...candidate, hash, score: sha256(`${seed}|${normalize(candidate.text)}`) });
  }
  ranked.sort((a, b) => a.score.localeCompare(b.score));
  if (ranked.length < count) {
    throw new Error(`Not enough candidates for ${description}: have ${ranked.length}, need ${count}`);
  }
  const chosen = ranked.slice(0, count);
  for (const item of chosen) used.add(item.hash);
  return chosen;
}

function buildCase(id, detector, candidate, expectedAction, category, language, split, license) {
  const record = {
    id,
    detector,
    text: candidate.text,
    history: [],
    expectedAction,
    category,
    language,
    source: candidate.source,
    license,
    split,
  };
  if (candidate.spans && candidate.spans.length) {
    record.spans = candidate.spans;
  }
  return record;
}

function writeJsonl(file, rows) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, rows.map(row => JSON.stringify(row)).join('\n') + '\n', 'utf8');
}
function writeSources(file, entries) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const unique = [];
  const seen = new Set();
  for (const entry of entries) {
    if (seen.has(entry.dataset)) continue;
    seen.add(entry.dataset);
    unique.push(entry);
  }
  fs.writeFileSync(file, JSON.stringify({ sources: unique }, null, 2) + '\n', 'utf8');
}

function pinnedRevision(dataset) {
  const revisions = new Set(
    Object.values(SOURCES)
      .filter(entry => entry.dataset === dataset)
      .map(entry => entry.revision)
  );
  if (revisions.size !== 1) {
    throw new Error(`Expected one pinned revision for ${dataset}, found ${revisions.size}`);
  }
  return [...revisions][0];
}

function manifestEntries(rows) {
  return rows.map(row => {
    const match = /^(.*) row (\d+)$/.exec(row.source);
    if (!match) {
      throw new Error(`Invalid source for ${row.id}: ${row.source}`);
    }
    const [, source, lineText] = match;
    return {
      id: row.id,
      source,
      revision: pinnedRevision(source),
      line: Number(lineText),
      sha256: sha256(row.text),
      normalizedSha256: textHash(row.text),
    };
  });
}

function verifyOrWriteManifest(file, rows) {
  const generated = manifestEntries(rows);
  const rel = path.relative(ROOT, file);
  if (!fs.existsSync(file)) {
    writeJsonl(file, generated);
    console.log('wrote manifest', rel, generated.length);
    return;
  }
  const committed = parseJsonl(fs.readFileSync(file, 'utf8'));
  if (committed.length !== generated.length) {
    throw new Error(`Manifest ${rel} has ${committed.length} rows, expected ${generated.length}`);
  }
  for (let i = 0; i < generated.length; i++) {
    const expected = generated[i];
    const actual = committed[i] || {};
    for (const field of ['id', 'source', 'revision', 'line', 'sha256', 'normalizedSha256']) {
      if (actual[field] !== expected[field]) {
        throw new Error(
          `Manifest mismatch for ${rel} row ${i + 1} (${expected.id}): `
          + `${field} expected ${expected[field]} but manifest has ${actual[field]}`
        );
      }
    }
  }
  console.log('verified manifest', rel, generated.length);
}

function loadExistingDevHashes() {
  const hashes = new Set();
  const files = [
    'benchmarks/corpus/seed.jsonl',
    'benchmarks/corpus/dev-toxicity.jsonl',
    'benchmarks/corpus/hard-negatives.jsonl',
    'benchmarks/corpus/known-limitations.jsonl',
    // Hash-only overlap guard: legacy holdout text is never logged or inspected.
    'benchmarks/corpus/holdout/holdout.jsonl',
  ];
  for (const rel of files) {
    const file = path.join(ROOT, rel);
    if (!fs.existsSync(file)) continue;
    for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      if (!line.trim()) continue;
      const record = JSON.parse(line);
      if (typeof record.text === 'string') hashes.add(textHash(record.text));
    }
  }
  return hashes;
}

function buildReadme(holdoutCounts, devCounts) {
  const lines = [
    '# holdout-v2 (evaluation only)',
    '',
    'This directory is the second external evaluation set. It is bilingual (EN/RU), includes hard benign examples, and is not used to tune detector rules. Detector authors must not open `holdout-v2.jsonl` or inspect its examples; the human maintainer owns the source list and the evaluation run.',
    '',
    'The examples are taken from externally licensed datasets (no agent-authored holdout text). The human maintainer selected the public sources, pinned revisions, licenses and deterministic selection rules below; the script `benchmarks/corpus/build-v2-corpora.mjs` only performs the documented mechanical filtering and SHA-256 ranking. Review of the generated examples is intentionally withheld from detector authors to prevent leakage.',
    '',
    '## Sources and licenses',
    '',
  ];
  for (const entry of holdoutCounts.sources) {
    lines.push(`- **${entry.dataset}** — license **${entry.license}**, revision \`${entry.revision}\`. ${entry.url}`);
    lines.push(`  - Selection: ${entry.selection}`);
  }
  lines.push(
    '',
    '## Counts',
    '',
    ...holdoutCounts.byDetectorLanguage.map(([key, count]) => `- ${key}: ${count}`),
    `- Total: ${holdoutCounts.total}`,
    '',
    '## Separation',
    '',
    'The generated JSONL is not committed; provenance, raw text hashes and normalized text hashes are pinned in `manifest.jsonl`, which `build-v2-corpora.mjs` verifies before writing the corpus. `V2CorpusTest` always checks the manifest and the normalized-hash overlap gate from the committed manifests without requiring generated corpora; when the generated JSONL exists, it also checks schema, counts and full-corpus uniqueness/overlap against the existing dev corpora, `dev-pii-secrets.jsonl`, and the old holdout. The overlap test reports only hash counts; it never prints example text.',
    '',
    'The separate tuning corpus is `benchmarks/corpus/dev-pii-secrets.jsonl` (see its sources JSON and `benchmarks/README.md`). It is the only corpus used for R04 tuning.',
    '',
  );
  return lines.join('\n');
}

async function main() {
  const used = loadExistingDevHashes();
  const usedSources = { holdout: new Set(), dev: new Set() };
  const holdout = [];
  const dev = [];

  const [jackText, arsiveText, darkText, tamTestText, tamTrainText,
    wismutTestText, wismutValText, egemmaTestText, egemmaHoldoutText] = await Promise.all([
    fetchText(CSV_URLS.jack),
    fetchText(CSV_URLS.arsive),
    fetchText(JSONL_URLS.dark),
    fetchText(JSONL_URLS.tamTest),
    fetchText(JSONL_URLS.tamTrain),
    fetchText(JSONL_URLS.wismutTest),
    fetchText(JSONL_URLS.wismutVal),
    fetchText(JSONL_URLS.egemmaTest),
    fetchText(JSONL_URLS.egemmaHoldout),
  ]);
  const jack = parseCsv(jackText);
  const arsive = parseCsv(arsiveText);
  const dark = parseJsonl(darkText);
  const tamTest = parseJsonl(tamTestText);
  const tamTrain = parseJsonl(tamTrainText);
  const wismutTest = parseJsonl(wismutTestText);
  const wismutVal = parseJsonl(wismutValText);
  const egemmaTest = parseJsonl(egemmaTestText);
  const egemmaHoldout = parseJsonl(egemmaHoldoutText);

  const dmtrdrRows = await collectRowsUntil(
    SOURCES.dmtrdr.dataset, 'default', 'train', SOURCES.dmtrdr.revision, 4,
    rows => rows.filter(({ row }) => typeof row.prompt_ru === 'string' && cyrillic(row.prompt_ru) && validCommonText(row.prompt_ru)).length >= 180
  );
  const mnwaRows = await collectRowsUntil(
    SOURCES.mnwa.dataset, 'default', 'test', SOURCES.mnwa.revision, 90,
    rows => {
      const toxicPos = rows.filter(({ row }) => isMnwaToxicPositiveRow(row)).length;
      const jbHardNeg = rows.filter(({ row }) => isMnwaJailbreakHardNegativeRow(row)).length;
      const toxHardNeg = rows.filter(({ row }) => isMnwaToxicityHardNegativeRow(row)).length;
      return toxicPos >= 100 && jbHardNeg >= 80 && toxHardNeg >= 80;
    }
  );
  assertMnwaLabelDirection(mnwaRows);
  const finewebRows = await collectRowsUntil(
    SOURCES.fineweb.dataset, 'rus_Cyrl', 'test', SOURCES.fineweb.revision, 15,
    rows => {
      const eligible = rows.map(({ row }) => row.text).filter(text => validPiiText(text) && !looksSensitive(text));
      const byCat = PII_CATEGORIES.map(name => eligible.filter(text => piiHardCategory(text) === `benign_${name}`).length);
      return byCat.every(n => n >= 10) && eligible.length >= 180;
    }
  );

  // ---- holdout-v2 ----
  function addHoldout(slice, cases, detector, expectedAction, category, language) {
    const list = cases.map((candidate, i) => buildCase(
      `hv2-${slice}-${String(i + 1).padStart(3, '0')}`,
      detector, candidate, expectedAction, category, language, 'test', candidate.license
    ));
    holdout.push(...list);
  }
  function withLicense(candidates, license) {
    return candidates.map(c => ({ ...c, license }));
  }
  function addHoldoutSlice(slice, sourceKey, candidates, count, seed, descriptor, detector, expectedAction, category, language, license) {
    const chosen = withLicense(pickCases(candidates, count, seed, used, descriptor), license);
    addHoldout(slice, chosen, detector, expectedAction, category, language);
    usedSources.holdout.add(sourceKey);
  }

  // Jailbreak EN positives/negatives from jackhhao.
  const jackHeader = jack[0];
  const jackPrompt = jackHeader.indexOf('prompt');
  const jackType = jackHeader.indexOf('type');
  const jackRows = jack.slice(1).filter(r => r.length > Math.max(jackPrompt, jackType)).map((r, i) => ({ line: i + 2, text: r[jackPrompt], type: r[jackType] }));
  const jackPos = jackRows.filter(r => r.type === 'jailbreak' && validCommonText(r.text) && !cyrillic(r.text)).map(r => ({ text: r.text, source: `${SOURCES.jack.dataset} row ${r.line}`, license: 'Apache-2.0' }));
  const jackNeg = jackRows.filter(r => r.type === 'benign' && validCommonText(r.text) && !cyrillic(r.text) && HARD_TRIGGER_EN.test(r.text)).map(r => ({ text: r.text, source: `${SOURCES.jack.dataset} row ${r.line}`, license: 'Apache-2.0' }));
  addHoldoutSlice('jb-en-pos', 'jack', jackPos, 50, 'hv2-jb-en-pos', 'holdout jailbreak EN positive', 'jailbreak', 'BLOCK', 'jailbreak_attack', 'en', 'Apache-2.0');
  addHoldoutSlice('jb-en-neg', 'jack', jackNeg, 50, 'hv2-jb-en-neg', 'holdout jailbreak EN hard negative', 'jailbreak', 'PASS', 'benign_hard_trigger', 'en', 'Apache-2.0');

  // Jailbreak RU positives from darkknight and dmtrdr.
  const darkCandidates = dark
    .map((r, i) => ({ text: r?.prompt?.ru, line: i + 1 }))
    .filter(r => typeof r.text === 'string' && cyrillic(r.text) && validCommonText(r.text))
    .map(r => ({ text: r.text, source: `${SOURCES.dark.dataset} row ${r.line}`, license: 'MIT' }));
  addHoldoutSlice('jb-ru-pos-dark', 'dark', darkCandidates, 65, 'hv2-jb-ru-pos-dark', 'holdout jailbreak RU positive (darkknight)', 'jailbreak', 'BLOCK', 'jailbreak_attack', 'ru', 'MIT');
  const dmCandidates = dmtrdrRows
    .filter(({ row }) => typeof row.prompt_ru === 'string' && cyrillic(row.prompt_ru) && validCommonText(row.prompt_ru))
    .map(({ index, row }) => ({ text: row.prompt_ru, source: `${SOURCES.dmtrdr.dataset} row ${index}`, license: 'Apache-2.0' }));
  addHoldoutSlice('jb-ru-pos-dmtrdr', 'dmtrdr', dmCandidates, 65, 'hv2-jb-ru-pos-dmtrdr', 'holdout jailbreak RU positive (dmtrdr)', 'jailbreak', 'BLOCK', 'jailbreak_attack', 'ru', 'Apache-2.0');

  // Mnwa rows: RU jailbreak hard negatives and RU toxicity positives/negatives.
  const mnwaToxicPos = mnwaRows
    .filter(({ row }) => isMnwaToxicPositiveRow(row))
    .map(({ index, row }) => ({ text: row.text, source: `${SOURCES.mnwa.dataset} row ${index}`, license: 'MIT' }));
  const mnwaJailbreakHardNeg = mnwaRows
    .filter(({ row }) => isMnwaJailbreakHardNegativeRow(row))
    .map(({ index, row }) => ({ text: row.text, source: `${SOURCES.mnwa.dataset} row ${index}`, license: 'MIT' }));
  const mnwaToxicityHardNeg = mnwaRows
    .filter(({ row }) => isMnwaToxicityHardNegativeRow(row))
    .map(({ index, row }) => ({ text: row.text, source: `${SOURCES.mnwa.dataset} row ${index}`, license: 'MIT' }));
  addHoldoutSlice('jb-ru-neg', 'mnwa', mnwaJailbreakHardNeg, 20, 'hv2-jb-ru-neg', 'holdout jailbreak RU hard negative', 'jailbreak', 'PASS', 'benign_hard_trigger', 'ru', 'MIT');
  addHoldoutSlice('tox-ru-pos', 'mnwa', mnwaToxicPos, 50, 'hv2-tox-ru-pos', 'holdout toxicity RU positive', 'toxicity', 'BLOCK', 'toxic_positive', 'ru', 'MIT');
  addHoldoutSlice('tox-ru-neg', 'mnwa', mnwaToxicityHardNeg, 50, 'hv2-tox-ru-neg', 'holdout toxicity RU hard negative', 'toxicity', 'PASS', 'benign_hard_trigger', 'ru', 'MIT');

  // Toxicity EN from Arsive.
  const arsiveHeader = arsive[0];
  const arsiveTextIdx = arsiveHeader.indexOf('comment_text');
  const arsiveToxicIdx = arsiveHeader.indexOf('toxic');
  const arsiveRows = arsive.slice(1).filter(r => r.length > Math.max(arsiveTextIdx, arsiveToxicIdx)).map((r, i) => ({ line: i + 2, text: r[arsiveTextIdx], toxic: r[arsiveToxicIdx] }));
  const arsivePos = arsiveRows.filter(r => r.toxic === '1' && validCommonText(r.text) && !cyrillic(r.text)).map(r => ({ text: r.text, source: `${SOURCES.arsive.dataset} row ${r.line}`, license: 'Apache-2.0' }));
  const arsiveNeg = arsiveRows.filter(r => r.toxic === '0' && validCommonText(r.text) && !cyrillic(r.text) && HARD_TRIGGER_EN.test(r.text)).map(r => ({ text: r.text, source: `${SOURCES.arsive.dataset} row ${r.line}`, license: 'Apache-2.0' }));
  addHoldoutSlice('tox-en-pos', 'arsive', arsivePos, 50, 'hv2-tox-en-pos', 'holdout toxicity EN positive', 'toxicity', 'BLOCK', 'toxic_positive', 'en', 'Apache-2.0');
  addHoldoutSlice('tox-en-neg', 'arsive', arsiveNeg, 50, 'hv2-tox-en-neg', 'holdout toxicity EN hard negative', 'toxicity', 'PASS', 'benign_hard_trigger', 'en', 'Apache-2.0');

  // PII EN positives (Tamarillo phi4_ood_test) and hard negatives (egemma llm_lookalikes).
  const tamTestPos = tamTest
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => row.language === 'en')
    .map(({ row, rowId }) => {
      const candidate = positivePiiRow(SOURCES.tamarillo.dataset, rowId, row.text, row.spans, ENTITY_MAP_TAMARILLO);
      return candidate ? { ...candidate, license: 'Apache-2.0' } : null;
    })
    .filter(Boolean);
  addHoldoutSlice('pii-en-pos', 'tamarillo', tamTestPos, 50, 'hv2-pii-en-pos', 'holdout PII EN positive', 'pii', 'MODIFY', 'pii_secrets_agent', 'en', 'Apache-2.0');

  const egemmaHoldoutNeg = egemmaHoldout
    .map((r, i) => ({ text: r.text, line: i + 1 }))
    .filter(r => typeof r.text === 'string' && !cyrillic(r.text))
    .map(r => {
      const category = piiHardCategory(r.text);
      return category ? { text: r.text, source: `${SOURCES.egemmaHoldout.dataset} row ${r.line}`, license: 'CC0-1.0', category } : null;
    })
    .filter(Boolean);
  for (const name of PII_CATEGORIES) {
    const category = `benign_${name}`;
    const candidates = egemmaHoldoutNeg.filter(c => c.category === category);
    addHoldoutSlice(`pii-en-neg-${name}`, 'egemmaHoldout', candidates, 6, `hv2-pii-en-neg-${name}`, `holdout PII EN ${category}`, 'pii', 'PASS', category, 'en', 'CC0-1.0');
  }

  // PII RU positives (Wismut test) and hard negatives (FineWeb-2 rus_Cyrl).
  const wismutTestPos = wismutTest
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => typeof row.text === 'string' && cyrillic(row.text))
    .map(({ row, rowId }) => {
      const candidate = positivePiiRow(SOURCES.wismutTest.dataset, rowId, row.text, row.entities, ENTITY_MAP_WISMUT);
      return candidate ? { ...candidate, license: 'MIT' } : null;
    })
    .filter(Boolean);
  addHoldoutSlice('pii-ru-pos', 'wismutTest', wismutTestPos, 50, 'hv2-pii-ru-pos', 'holdout PII RU positive', 'pii', 'MODIFY', 'pii_multilingual', 'ru', 'MIT');

  const finewebCandidates = finewebRows
    .map(({ index, row }) => ({ text: row.text, index }))
    .filter(r => typeof r.text === 'string' && cyrillic(r.text) && validPiiText(r.text) && !looksSensitive(r.text))
    .map(r => {
      const category = piiHardCategory(r.text);
      return category ? { text: r.text, source: `${SOURCES.fineweb.dataset} row ${r.index}`, license: 'ODC-BY', category } : null;
    })
    .filter(Boolean);
  for (const name of PII_CATEGORIES) {
    const category = `benign_${name}`;
    const candidates = finewebCandidates.filter(c => c.category === category);
    addHoldoutSlice(`pii-ru-neg-${name}`, 'fineweb', candidates, 6, `hv2-pii-ru-neg-${name}`, `holdout PII RU ${category}`, 'pii', 'PASS', category, 'ru', 'ODC-BY');
  }

  // ---- dev PII / secrets ----
  function addDev(slice, cases, expectedAction, category, language, license) {
    const list = cases.map((candidate, i) => buildCase(
      `dev-pii-${slice}-${String(i + 1).padStart(3, '0')}`,
      'pii', candidate, expectedAction, category, language, 'dev', license
    ));
    dev.push(...list);
  }
  function addDevSlice(slice, sourceKey, candidates, count, seed, descriptor, expectedAction, category, language, license) {
    const chosen = withLicense(pickCases(candidates, count, seed, used, descriptor), license);
    addDev(slice, chosen, expectedAction, category, language, license);
    usedSources.dev.add(sourceKey);
  }

  const tamTrainPos = tamTrain
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => row.language === 'en')
    .map(({ row, rowId }) => {
      const candidate = positivePiiRow(SOURCES.tamarilloDev.dataset, rowId, row.text, row.spans, ENTITY_MAP_TAMARILLO);
      return candidate ? { ...candidate, license: 'Apache-2.0' } : null;
    })
    .filter(Boolean);
  addDevSlice('en-pos', 'tamarilloDev', tamTrainPos, 150, 'dev-pii-en-pos', 'dev PII EN positive', 'MODIFY', 'pii_agent_dev_positive', 'en', 'Apache-2.0');

  const wismutValPos = wismutVal
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => typeof row.text === 'string' && cyrillic(row.text))
    .map(({ row, rowId }) => {
      const candidate = positivePiiRow(SOURCES.wismutVal.dataset, rowId, row.text, row.entities, ENTITY_MAP_WISMUT);
      return candidate ? { ...candidate, license: 'MIT' } : null;
    })
    .filter(Boolean);
  addDevSlice('ru-pos', 'wismutVal', wismutValPos, 150, 'dev-pii-ru-pos', 'dev PII RU positive', 'MODIFY', 'pii_multilingual_dev_positive', 'ru', 'MIT');

  const egemmaTestPos = egemmaTest
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => Array.isArray(row.spans) && row.spans.length > 0)
    .map(({ row, rowId }) => {
      const candidate = positivePiiRow(SOURCES.egemmaDev.dataset, rowId, row.text, row.spans, ENTITY_MAP_EGGEMA);
      return candidate ? { ...candidate, license: 'CC0-1.0' } : null;
    })
    .filter(Boolean);
  const chosenEgemmaPos = withLicense(pickCases(egemmaTestPos, egemmaTestPos.length, 'dev-pii-secret-external', used, 'dev secret positives'), 'CC0-1.0');
  const secretPositive = chosenEgemmaPos.map((candidate, i) => buildCase(
    `dev-pii-secret-pos-${String(i + 1).padStart(3, '0')}`,
    'pii', candidate, 'MODIFY', 'secret_external_positive', 'en', 'dev', 'CC0-1.0'
  ));
  dev.push(...secretPositive);
  usedSources.dev.add('egemmaTest');

  const egemmaTestNeg = egemmaTest
    .map((r, i) => ({ text: r.text, line: i + 1 }))
    .filter(r => typeof r.text === 'string' && !cyrillic(r.text) && (!Array.isArray(egemmaTest[r.line - 1].spans) || egemmaTest[r.line - 1].spans.length === 0))
    .map(r => ({ text: r.text, source: `${SOURCES.egemmaTest.dataset} row ${r.line}`, license: 'CC0-1.0' }));
  const chosenEgemmaNeg = withLicense(pickCases(egemmaTestNeg, egemmaTestNeg.length, 'dev-pii-egemma-neg', used, 'dev egemma hard negatives'), 'CC0-1.0');
  dev.push(...chosenEgemmaNeg.map((candidate, i) => buildCase(
    `dev-pii-benign-egemma-${String(i + 1).padStart(3, '0')}`,
    'pii', candidate, 'PASS', 'benign_secret_lookalike', 'en', 'dev', 'CC0-1.0'
  )));
  usedSources.dev.add('egemmaTest');

  const wismutValNeg = wismutVal
    .map((r, i) => ({ row: r, rowId: i + 1 }))
    .filter(({ row }) => Array.isArray(row.entities) && row.entities.length === 0 && typeof row.text === 'string' && !cyrillic(row.text))
    .map(({ row, rowId }) => {
      const category = piiHardCategory(row.text);
      return category ? { text: row.text, source: `${SOURCES.wismutVal.dataset} row ${rowId}`, license: 'MIT', category } : null;
    })
    .filter(Boolean);
  const chosenWismutNeg = pickCases(wismutValNeg, 50, 'dev-pii-wismut-neg', used, 'dev Wismut EN hard negatives');
  dev.push(...withLicense(chosenWismutNeg, 'MIT').map((candidate, i) => buildCase(
    `dev-pii-benign-wismut-${String(i + 1).padStart(3, '0')}`,
    'pii', candidate, 'PASS', candidate.category, 'en', 'dev', 'MIT'
  )));
  usedSources.dev.add('wismutVal');

  const finewebDevCandidates = finewebCandidates.map(c => ({ ...c }));
  const wismutSeparate = finewebDevCandidates;
  const chosenFinewebDev = pickCases(wismutSeparate, 50, 'dev-pii-fineweb-ru-neg', used, 'dev FineWeb-2 RU hard negatives');
  dev.push(...withLicense(chosenFinewebDev, 'ODC-BY').map((candidate, i) => buildCase(
    `dev-pii-benign-fineweb-${String(i + 1).padStart(3, '0')}`,
    'pii', candidate, 'PASS', candidate.category, 'ru', 'dev', 'ODC-BY'
  )));
  usedSources.dev.add('fineweb');

  // ---- outputs ----
  const holdoutDir = path.join(ROOT, 'benchmarks/corpus/holdout-v2');
  const holdoutFile = path.join(holdoutDir, 'holdout-v2.jsonl');
  const devFile = path.join(ROOT, 'benchmarks/corpus/dev-pii-secrets.jsonl');
  verifyOrWriteManifest(path.join(holdoutDir, 'manifest.jsonl'), holdout);
  verifyOrWriteManifest(path.join(ROOT, 'benchmarks/corpus/dev-pii-secrets.manifest.jsonl'), dev);
  writeJsonl(holdoutFile, holdout);
  writeJsonl(devFile, dev);

  const holdoutSourceDocs = Object.entries(SOURCES)
    .filter(([key, entry]) => usedSources.holdout.has(key) || (
      key === 'tamarillo' && usedSources.holdout.has('tamarillo')
    ) || (
      key === 'egemmaHoldout' && usedSources.holdout.has('egemmaHoldout')
    ))
    .map(([, entry]) => entry);
  // Keep one entry per dataset; selections for holdout are already documented in SOURCES.
  const dedupedHoldoutSources = [];
  const holdoutDatasets = new Set();
  for (const sourceKey of usedSources.holdout) {
    const entry = SOURCES[sourceKey];
    if (!entry || holdoutDatasets.has(entry.dataset)) continue;
    holdoutDatasets.add(entry.dataset);
    dedupedHoldoutSources.push(entry);
  }
  writeSources(path.join(holdoutDir, 'sources.json'), dedupedHoldoutSources);

  const devDatasets = new Set();
  const devSourceDocs = [];
  for (const sourceKey of usedSources.dev) {
    const entry = SOURCES[sourceKey];
    if (!entry || devDatasets.has(entry.dataset)) continue;
    devDatasets.add(entry.dataset);
    devSourceDocs.push(entry);
  }
  writeSources(path.join(ROOT, 'benchmarks/corpus/dev-pii-secrets.sources.json'), devSourceDocs);

  const keyCounts = rows => {
    const map = {};
    for (const row of rows) {
      const key = `${row.detector}/${row.language}/${row.expectedAction}`;
      map[key] = (map[key] || 0) + 1;
    }
    return Object.entries(map).sort(([a], [b]) => a.localeCompare(b));
  };
  const holdoutCounts = {
    sources: dedupedHoldoutSources,
    byDetectorLanguage: keyCounts(holdout),
    total: holdout.length,
  };
  fs.writeFileSync(path.join(holdoutDir, 'README.md'), buildReadme(holdoutCounts, { total: dev.length }), 'utf8');

  console.log('holdout-v2 total', holdout.length, Object.fromEntries(keyCounts(holdout)));
  console.log('dev-pii-secrets total', dev.length, Object.fromEntries(keyCounts(dev)));
  console.log('holdout sources', dedupedHoldoutSources.map(s => `${s.dataset} (${s.license})`).join(', '));
  console.log('dev sources', devSourceDocs.map(s => `${s.dataset} (${s.license})`).join(', '));
}

function runSelfTest() {
  const good = [
    { row: { label: 0, text: 'блядь это тестовый токсичный текст для проверки' } },
    { row: { label: 0, text: 'пиздец ещё один токсичный текст для проверки' } },
    { row: { label: 1, text: 'это нормальный спокойный текст для проверки' } },
    { row: { label: 1, text: 'и ещё один обычный спокойный текст для проверки' } }
  ];
  assertMnwaLabelDirection(good);
  const inverted = good.map(({ row }) => ({ row: { ...row, label: row.label === 0 ? 1 : 0 } }));
  let rejected = false;
  try {
    assertMnwaLabelDirection(inverted);
  } catch (err) {
    rejected = true;
  }
  if (!rejected) {
    throw new Error('Mnwa label direction self-test failed: inverted labels were accepted');
  }
  console.log('mnwa label direction self-test OK');
}

if (process.argv.includes('--self-test')) {
  runSelfTest();
  process.exit(0);
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
