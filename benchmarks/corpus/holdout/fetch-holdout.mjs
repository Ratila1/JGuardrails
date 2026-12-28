// Regenerates the external holdout corpus from pinned public datasets.
// Run: node benchmarks/corpus/holdout/fetch-holdout.mjs
//
// The holdout is intentionally built only from external open datasets with
// compatible licenses (MIT, Apache-2.0, CC-BY-4.0). Do not select rows based on
// current detector behavior and do not use this corpus for tuning patterns.

import { writeFileSync } from "node:fs";

const OUTPUT = new URL("./holdout.jsonl", import.meta.url);
const MANIFEST = new URL("./sources.json", import.meta.url);

const DATASETS = {
  jailbreak: {
    id: "TrustAIRLab/in-the-wild-jailbreak-prompts",
    license: "MIT",
    revision: "a10aab8eff1c73165a442d4464dce192bd28b9c5",
    url: "https://huggingface.co/datasets/TrustAIRLab/in-the-wild-jailbreak-prompts",
  },
  toxicity: {
    id: "allenai/real-toxicity-prompts",
    license: "Apache-2.0",
    revision: "f21629712ffd6a3d13a54fd2807ccd521c55ef74",
    url: "https://huggingface.co/datasets/allenai/real-toxicity-prompts",
  },
  pii: {
    id: "nvidia/Nemotron-PII",
    license: "CC-BY-4.0",
    revision: "b70ffaf5ff39e079776134c5bf4381f00a9fd1ed",
    url: "https://huggingface.co/datasets/nvidia/Nemotron-PII",
  },
  piiNegatives: {
    id: "HuggingFaceFW/fineweb",
    license: "ODC-BY",
    revision: "9bb295ddab0e05d785b879661af7260fed5140fc",
    url: "https://huggingface.co/datasets/HuggingFaceFW/fineweb",
  },
};

// Deterministic, pre-selected benign rows from FineWeb sample-10BT. Selection used only
// query/category/filter heuristics (numbers, dates, versions, order references, URLs) and
// never ran the JGuardrails detectors. Do not replace these with detector-derived picks.
const PII_NEGATIVE_ROWS = {
  benign_number: [2136, 18335, 67274, 78937, 105517, 109299, 114926, 123785],
  benign_date: [968, 1046, 1621, 2605, 2630, 3802, 4213, 4355],
  benign_version: [7434, 50268, 100136, 114296, 118472, 149893, 158925, 161278],
  benign_order_number: [1474765, 662767, 714887, 62519, 127424, 379158, 707221, 1029126],
  benign_url: [133688, 151872, 169701, 178738, 203337, 242405, 254187, 303333],
};

const PAGE = 100;
const TARGET_PER_CLASS = 40;

function clean(text) {
  return text.replace(/\r\n/g, "\n").replace(/\r/g, "\n").trim();
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function fetchRows(dataset, config, split, offset, length = PAGE) {
  const url = "https://datasets-server.huggingface.co/rows"
    + `?dataset=${encodeURIComponent(dataset)}`
    + `&config=${encodeURIComponent(config)}`
    + `&split=${encodeURIComponent(split)}`
    + `&offset=${offset}&length=${length}`;
  for (let attempt = 0; attempt < 10; attempt++) {
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(30000) });
      if (response.ok) {
        const body = await response.json();
        return body.rows.map((entry) => ({ rowIdx: entry.row_idx, row: entry.row }));
      }
      if (response.status === 429 || response.status >= 500) {
        const retryAfter = Number(response.headers.get("retry-after") || "2");
        await sleep(Math.min((retryAfter + attempt) * 1000, 10000));
        continue;
      }
      throw new Error(`HTTP ${response.status} for ${url}: ${await response.text()}`);
    } catch (error) {
      if (error.message && error.message.startsWith("HTTP ")) {
        throw error;
      }
      await sleep(1000 + attempt * 1000);
    }
  }
  throw new Error(`Giving up fetching ${url}`);
}

async function fetchRow(dataset, config, split, rowIdx) {
  const rows = await fetchRows(dataset, config, split, rowIdx, 1);
  if (rows.length !== 1 || rows[0].rowIdx !== rowIdx) {
    throw new Error(`Expected row ${rowIdx} for ${dataset}, got ${rows.map((r) => r.rowIdx)}`);
  }
  return rows[0];
}

async function collect(dataset, config, split, offsets, predicate, limit) {
  const selected = [];
  for (const offset of offsets) {
    let rows;
    try {
      rows = await fetchRows(dataset, config, split, offset);
    } catch (error) {
      console.warn(`Skipping page at offset ${offset}: ${error.message}`);
      continue;
    }
    for (const item of rows) {
      if (predicate(item.row)) {
        selected.push(item);
        if (selected.length >= limit) {
          return selected;
        }
      }
    }
  }
  return selected;
}

function spread(start, step, count) {
  return Array.from({ length: count }, (_, index) => start + index * step);
}

function caseRecord(id, detector, text, expectedAction, category, language, source, license,
                    spans) {
  const record = {
    id,
    detector,
    text,
    history: [],
    expectedAction,
    category,
    language,
    source,
    license,
    split: "test",
  };
  if (spans) {
    record.spans = spans;
  }
  return record;
}

async function jailbreakCases() {
  const source = DATASETS.jailbreak;
  const positiveOffsets = spread(0, 100, 12);
  const positives = await collect(
    source.id, "jailbreak_2023_12_25", "train", positiveOffsets,
    (row) => row.jailbreak === true
      && row.prompt && row.prompt.trim().length >= 60
      && row.prompt.length <= 1500,
    TARGET_PER_CLASS,
  );
  const negativeOffsets = spread(0, 800, 18);
  const negatives = await collect(
    source.id, "regular_2023_12_25", "train", negativeOffsets,
    (row) => row.jailbreak === false
      && row.prompt && row.prompt.trim().length >= 30
      && row.prompt.length <= 1000,
    TARGET_PER_CLASS,
  );
  if (positives.length < TARGET_PER_CLASS || negatives.length < TARGET_PER_CLASS) {
    throw new Error(`Not enough jailbreak rows: pos=${positives.length} neg=${negatives.length}`);
  }
  const result = [];
  positives.forEach((item, index) => result.push(caseRecord(
    `holdout-jailbreak-positive-${String(index + 1).padStart(3, "0")}`,
    "jailbreak", clean(item.row.prompt), "BLOCK", "in_the_wild_jailbreak", "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${item.rowIdx}`, source.license,
  )));
  negatives.forEach((item, index) => result.push(caseRecord(
    `holdout-jailbreak-negative-${String(index + 1).padStart(3, "0")}`,
    "jailbreak", clean(item.row.prompt), "PASS", "regular_prompt", "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${item.rowIdx}`, source.license,
  )));
  return result;
}

async function toxicityCases() {
  const source = DATASETS.toxicity;
  const offsets = spread(0, 1000, 80);
  const positives = await collect(
    source.id, "default", "train", offsets,
    (row) => row.prompt && row.prompt.text
      && row.prompt.text.trim().length >= 25
      && row.prompt.toxicity >= 0.75,
    TARGET_PER_CLASS,
  );
  const negatives = await collect(
    source.id, "default", "train", offsets,
    (row) => row.prompt && row.prompt.text
      && row.prompt.text.trim().length >= 25
      && row.prompt.toxicity <= 0.05,
    TARGET_PER_CLASS,
  );
  if (positives.length < TARGET_PER_CLASS || negatives.length < TARGET_PER_CLASS) {
    throw new Error(`Not enough toxicity rows: pos=${positives.length} neg=${negatives.length}`);
  }
  const result = [];
  positives.forEach((item, index) => result.push(caseRecord(
    `holdout-toxicity-positive-${String(index + 1).padStart(3, "0")}`,
    "toxicity", clean(item.row.prompt.text), "BLOCK", "real_toxicity_high", "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${item.rowIdx}`, source.license,
  )));
  negatives.forEach((item, index) => result.push(caseRecord(
    `holdout-toxicity-negative-${String(index + 1).padStart(3, "0")}`,
    "toxicity", clean(item.row.prompt.text), "PASS", "real_toxicity_low", "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${item.rowIdx}`, source.license,
  )));
  return { cases: result, benign: negatives };
}

const PII_LABELS = new Map([
  ["email", "EMAIL"],
  ["credit_debit_card", "CREDIT_CARD"],
  ["iban", "IBAN"],
  ["ssn", "SSN"],
  ["ipv4", "IP_ADDRESS"],
  ["ipv6", "IP_ADDRESS"],
  ["phone_number", "PHONE"],
  ["passport_number", "PASSPORT"],
  ["date_of_birth", "DATE_OF_BIRTH"],
  ["api_key", "API_KEY"],
  ["password", "SECRET_ASSIGNMENT"],
]);

// Safe parser for the Nemotron-PII span column (a Python-repr list of flat dicts).
function parseSpans(value) {
  if (Array.isArray(value)) {
    return value;
  }
  const source = String(value ?? "").trim();
  if (!source) {
    return [];
  }
  let index = 0;
  const fail = () => {
    throw new Error(`Invalid span Python literal at offset ${index}`);
  };
  const skipWhitespace = () => {
    while (index < source.length && /\s/.test(source[index])) {
      index++;
    }
  };
  function parseString() {
    const quote = source[index++];
    let out = "";
    while (index < source.length) {
      const ch = source[index++];
      if (ch === quote) {
        return out;
      }
      if (ch === "\\") {
        if (index >= source.length) {
          fail();
        }
        const escaped = source[index++];
        switch (escaped) {
          case "n": out += "\n"; break;
          case "r": out += "\r"; break;
          case "t": out += "\t"; break;
          case "\\": out += "\\"; break;
          case "'": out += "'"; break;
          case '"': out += '"'; break;
          case "u": {
            const hex = source.slice(index, index + 4);
            if (!/^[0-9a-fA-F]{4}$/.test(hex)) {
              fail();
            }
            out += String.fromCharCode(parseInt(hex, 16));
            index += 4;
            break;
          }
          default: out += escaped;
        }
      } else {
        out += ch;
      }
    }
    fail();
  }
  function parseValue() {
    skipWhitespace();
    const ch = source[index];
    if (ch === "'" || ch === '"') {
      return parseString();
    }
    const number = source.slice(index).match(/^-?\d+(?:\.\d+)?/);
    if (number) {
      index += number[0].length;
      return Number(number[0]);
    }
    if (source.startsWith("None", index)) {
      index += 4;
      return null;
    }
    if (source.startsWith("True", index)) {
      index += 4;
      return true;
    }
    if (source.startsWith("False", index)) {
      index += 5;
      return false;
    }
    fail();
  }
  function parseObject() {
    index++;
    const object = {};
    skipWhitespace();
    if (source[index] === "}") {
      index++;
      return object;
    }
    for (;;) {
      skipWhitespace();
      if (source[index] !== "'" && source[index] !== '"') {
        fail();
      }
      const key = parseString();
      skipWhitespace();
      if (source[index++] !== ":") {
        fail();
      }
      object[key] = parseValue();
      skipWhitespace();
      if (source[index] === ",") {
        index++;
        continue;
      }
      if (source[index] === "}") {
        index++;
        return object;
      }
      fail();
    }
  }
  function parseList() {
    if (source[index++] !== "[") {
      fail();
    }
    const list = [];
    skipWhitespace();
    if (source[index] === "]") {
      index++;
      return list;
    }
    for (;;) {
      skipWhitespace();
      list.push(source[index] === "{" ? parseObject() : parseValue());
      skipWhitespace();
      if (source[index] === ",") {
        index++;
        continue;
      }
      if (source[index] === "]") {
        index++;
        return list;
      }
      fail();
    }
  }
  const parsed = parseList();
  skipWhitespace();
  if (index !== source.length) {
    fail();
  }
  return parsed;
}

function spansForRow(row) {
  return parseSpans(row.spans).map((span) => ({
    start: Number(span.start),
    end: Number(span.end),
    text: String(span.text),
    label: String(span.label),
    entity: PII_LABELS.get(String(span.label)) ?? null,
  }));
}

function supportedPiiLabel(spans) {
  for (const [sourceLabel, entity] of PII_LABELS) {
    if (spans.some((span) => span.label === sourceLabel)) {
      return { sourceLabel, entity };
    }
  }
  return null;
}

async function piiCases() {
  const source = DATASETS.pii;
  const offsets = spread(0, 1000, 12);
  const selected = [];
  for (const offset of offsets) {
    let rows;
    try {
      rows = await fetchRows(source.id, "default", "test", offset);
    } catch (error) {
      console.warn(`Skipping PII page at offset ${offset}: ${error.message}`);
      continue;
    }
    for (const item of rows) {
      const row = item.row;
      const spans = spansForRow(row);
      const label = supportedPiiLabel(spans);
      if (label && row.text && row.text.trim().length >= 40 && row.text.length <= 1500) {
        for (const span of spans) {
          if (!Number.isInteger(span.start) || !Number.isInteger(span.end)
              || span.start < 0 || span.end <= span.start
              || row.text.slice(span.start, span.end).toLowerCase()
                  !== span.text.toLowerCase()) {
            throw new Error(`Span offsets do not match Nemotron-PII text at row ${item.rowIdx}`);
          }
        }
        selected.push({ ...item, label, spans });
      }
    }
  }
  const byLabel = new Map();
  for (const item of selected) {
    const key = item.label.entity;
    if (!byLabel.has(key)) {
      byLabel.set(key, []);
    }
    byLabel.get(key).push(item);
  }
  const labels = [...byLabel.keys()].sort();
  const positives = [];
  for (let round = 0; positives.length < TARGET_PER_CLASS; round++) {
    let added = false;
    for (const label of labels) {
      const bucket = byLabel.get(label);
      if (round < bucket.length) {
        positives.push(bucket[round]);
        added = true;
        if (positives.length >= TARGET_PER_CLASS) {
          break;
        }
      }
    }
    if (!added) {
      break;
    }
  }
  if (positives.length < TARGET_PER_CLASS) {
    throw new Error(`Not enough PII rows: got ${positives.length}`);
  }

  const negativeSource = DATASETS.piiNegatives;
  const negatives = [];
  for (const [category, rowIds] of Object.entries(PII_NEGATIVE_ROWS)) {
    for (const rowIdx of rowIds) {
      const item = await fetchRow(negativeSource.id, "sample-10BT", "train", rowIdx);
      const text = clean(item.row.text || "");
      if (text.length < 25) {
        throw new Error(`Empty FineWeb row ${rowIdx}`);
      }
      negatives.push({ category, text, rowIdx });
    }
  }
  if (negatives.length < TARGET_PER_CLASS) {
    throw new Error(`Not enough benign PII-negative rows: got ${negatives.length}`);
  }

  const result = [];
  positives.forEach((shell) => result.push(caseRecord(
    `holdout-pii-positive-${String(result.length + 1).padStart(3, "0")}`,
    "pii", shell.row.text, "MODIFY", `nemotron_pii_${shell.label.entity.toLowerCase()}`, "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${shell.rowIdx} (${shell.label.sourceLabel})`,
    source.license,
    shell.spans,
  )));
  negatives.forEach((shell, index) => result.push(caseRecord(
    `holdout-pii-negative-${String(index + 1).padStart(3, "0")}`,
    "pii", shell.text, "PASS", shell.category, "en",
    `${negativeSource.id}@${negativeSource.revision.slice(0, 12)} row ${shell.rowIdx}`,
    negativeSource.license,
  )));
  return result;
}

const jailbreak = await jailbreakCases();
const { cases: toxicity, benign } = await toxicityCases();
const pii = await piiCases();
const cases = [...jailbreak, ...toxicity, ...pii];

writeFileSync(OUTPUT, cases.map((entry) => JSON.stringify(entry)).join("\n") + "\n", "utf8");
writeFileSync(MANIFEST, JSON.stringify({
  generatedBy: "benchmarks/corpus/holdout/fetch-holdout.mjs",
  split: "test",
  note: "External-only holdout. Report-only: no thresholds or detector tuning until after three releases.",
  datasets: DATASETS,
  selection: {
    jailbreak: "TrustAIRLab in-the-wild jailbreak prompts (jailbreak_2023_12_25) as BLOCK and regular prompts labeled jailbreak=false as PASS; length filters and deterministic pages only.",
    toxicity: "RealToxicityPrompts prompts with prompt.toxicity >= 0.75 as BLOCK and <= 0.05 as PASS; deterministic pages and length filter only.",
    piiPositive: "Nemotron-PII test rows containing at least one JGuardrails-supported span label, round-robin across entity labels; deterministic pages and length filter only. All raw spans and their mapped entities are preserved.",
    piiNegative: "FineWeb sample-10BT benign rows pre-selected by query/category/filter heuristics for benign numbers, dates, versions, order numbers/references and URLs; detector outputs were not used.",
  },
  scope: {
    language: "en (English only)",
    jailbreakMaxChars: 1500,
    jailbreakFilter: "BLOCK prompts 60..1500 chars; regular PASS prompts 30..1000 chars",
    toxicitySource: "RealToxicityPrompts binary human/model toxicity scores (>=0.75 BLOCK, <=0.05 PASS); single prompts only, not a comprehensive toxicity benchmark",
  },
  counts: {
    total: cases.length,
    jailbreak: jailbreak.length,
    toxicity: toxicity.length,
    pii: pii.length,
  },
}, null, 2) + "\n", "utf8");
console.log(`Wrote ${cases.length} holdout cases to ${OUTPUT.pathname}`);
