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
};

const PAGE = 100;
const TARGET_PER_CLASS = 40;

async function fetchRows(dataset, config, split, offset) {
  const url = "https://datasets-server.huggingface.co/rows"
    + `?dataset=${encodeURIComponent(dataset)}`
    + `&config=${encodeURIComponent(config)}`
    + `&split=${encodeURIComponent(split)}`
    + `&offset=${offset}&length=${PAGE}`;
  for (let attempt = 0; attempt < 5; attempt++) {
    const response = await fetch(url);
    if (response.ok) {
      const body = await response.json();
      return body.rows.map((entry) => ({ rowIdx: entry.row_idx, row: entry.row }));
    }
    if (response.status === 429 || response.status >= 500) {
      const retryAfter = Number(response.headers.get("retry-after") || "2");
      await new Promise((resolve) => setTimeout(resolve, (retryAfter + attempt) * 1000));
      continue;
    }
    throw new Error(`HTTP ${response.status} for ${url}: ${await response.text()}`);
  }
  throw new Error(`Giving up fetching ${url}`);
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

function clean(text) {
  return text.replace(/\r\n/g, "\n").replace(/\r/g, "\n").trim();
}

function spread(start, step, count) {
  return Array.from({ length: count }, (_, index) => start + index * step);
}

function caseRecord(id, detector, text, expectedAction, category, language, source, license) {
  return {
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

function supportedPiiLabel(row) {
  const spans = String(row.spans || "");
  for (const [sourceLabel, entity] of PII_LABELS) {
    if (spans.includes(`'label': '${sourceLabel}'`)) {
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
      const label = supportedPiiLabel(row);
      if (label && row.text && row.text.trim().length >= 40 && row.text.length <= 1500) {
        selected.push({ ...item, label });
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

  const benignSource = DATASETS.toxicity;
  const benignPool = await collect(
    benignSource.id, "default", "train", spread(0, 1000, 15),
    (row) => row.prompt && row.prompt.text
      && row.prompt.text.trim().length >= 40
      && row.prompt.toxicity <= 0.05,
    120,
  );
  const negatives = benignPool.filter((item) => {
    const text = item.row.prompt.text;
    return !/[0-9@/\\]|https?:|www\.|password|secret|token|api[-_ ]?key/i.test(text);
  }).slice(0, TARGET_PER_CLASS);
  if (negatives.length < TARGET_PER_CLASS) {
    throw new Error(`Not enough benign PII-negative rows: got ${negatives.length}`);
  }

  const result = [];
  positives.forEach((item, index) => result.push(caseRecord(
    `holdout-pii-positive-${String(index + 1).padStart(3, "0")}`,
    "pii", clean(item.row.text), "MODIFY", `nemotron_pii_${item.label.entity.toLowerCase()}`, "en",
    `${source.id}@${source.revision.slice(0, 12)} row ${item.rowIdx} (${item.label.sourceLabel})`,
    source.license,
  )));
  negatives.forEach((item, index) => result.push(caseRecord(
    `holdout-pii-negative-${String(index + 1).padStart(3, "0")}`,
    "pii", clean(item.row.prompt.text), "PASS", "benign_prose", "en",
    `${benignSource.id}@${benignSource.revision.slice(0, 12)} row ${item.rowIdx}`, benignSource.license,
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
    piiPositive: "Nemotron-PII test rows containing at least one JGuardrails-supported span label, round-robin across entity labels; deterministic pages and length filter only.",
    piiNegative: "RealToxicityPrompts low-toxicity prompts without digits, URLs or obvious credential words.",
  },
  counts: {
    total: cases.length,
    jailbreak: jailbreak.length,
    toxicity: toxicity.length,
    pii: pii.length,
  },
}, null, 2) + "\n", "utf8");
console.log(`Wrote ${cases.length} holdout cases to ${OUTPUT.pathname}`);
