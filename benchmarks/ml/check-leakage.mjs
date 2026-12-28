#!/usr/bin/env node
// Leakage guard for benchmarks/ml: compares normalized SHA-256 hashes of ML texts with
// seed, hard-negatives, known-limitations, dev-toxicity, holdout-v1, holdout-v2 and
// dev-pii-secrets. Never prints example text; only hash counts are reported.
// Run: node benchmarks/ml/check-leakage.mjs
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const ML_MANIFEST = path.join(ROOT, 'benchmarks/ml/manifest.jsonl');
const ML_CORPORA = [
  'benchmarks/ml/corpora/jailbreak-train.jsonl',
  'benchmarks/ml/corpora/jailbreak-validation.jsonl',
  'benchmarks/ml/corpora/toxicity-train.jsonl',
  'benchmarks/ml/corpora/toxicity-validation.jsonl',
];
const REFERENCE_CORPORA = [
  'benchmarks/corpus/seed.jsonl',
  'benchmarks/corpus/hard-negatives.jsonl',
  'benchmarks/corpus/known-limitations.jsonl',
  'benchmarks/corpus/dev-toxicity.jsonl',
  'benchmarks/corpus/holdout/holdout.jsonl',
];
const OPTIONAL_GENERATED_REFERENCES = [
  { corpus: 'benchmarks/corpus/holdout-v2/holdout-v2.jsonl', manifest: 'benchmarks/corpus/holdout-v2/manifest.jsonl' },
  { corpus: 'benchmarks/corpus/dev-pii-secrets.jsonl', manifest: 'benchmarks/corpus/dev-pii-secrets.manifest.jsonl' },
];

function sha256(value) {
  return crypto.createHash('sha256').update(value, 'utf8').digest('hex');
}

function normalize(text) {
  return text.normalize('NFKC').toLowerCase().trim().replace(/\s+/g, ' ');
}

function parseJsonlFile(file) {
  if (!fs.existsSync(file)) {
    throw new Error(`Missing required file: ${path.relative(ROOT, file)}`);
  }
  const rows = [];
  const lines = fs.readFileSync(file, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    if (!line.trim()) continue;
    rows.push(JSON.parse(line));
  }
  return rows;
}

function mlHashes(manifest) {
  const generated = ML_CORPORA.every(rel => fs.existsSync(path.join(ROOT, rel)));
  const anyGenerated = ML_CORPORA.some(rel => fs.existsSync(path.join(ROOT, rel)));
  if (anyGenerated && !generated) {
    throw new Error('ML corpora directory is partially generated; run build-ml-corpora.mjs');
  }
  const normalized = new Set();
  const raw = new Set();
  if (generated) {
    const rows = [];
    for (const rel of ML_CORPORA) {
      rows.push(...parseJsonlFile(path.join(ROOT, rel)));
    }
    if (rows.length !== manifest.length) {
      throw new Error(`Generated ML corpora have ${rows.length} rows but manifest has ${manifest.length}`);
    }
    for (let i = 0; i < rows.length; i++) {
      if (rows[i].id !== manifest[i].id) {
        throw new Error(`Generated ML row ${i + 1} id does not match manifest`);
      }
      const rawHash = sha256(rows[i].text);
      const normalizedHash = sha256(normalize(rows[i].text));
      if (rawHash !== manifest[i].sha256 || normalizedHash !== manifest[i].normalizedSha256) {
        throw new Error(`Generated ML row ${i + 1} hash does not match manifest`);
      }
      normalized.add(normalizedHash);
      raw.add(rawHash);
    }
    return { normalized, raw, source: 'generated ML corpora' };
  }
  for (const entry of manifest) {
    normalized.add(entry.normalizedSha256);
    raw.add(entry.sha256);
  }
  return { normalized, raw, source: 'committed ML manifest hashes' };
}

function main() {
  const manifest = parseJsonlFile(ML_MANIFEST);
  const ml = mlHashes(manifest);
  if (ml.normalized.size !== manifest.length) {
    throw new Error(`Duplicate normalized hashes in ML corpora: ${manifest.length - ml.normalized.size}`);
  }

  const checks = [];
  const normalizedOverlapDetails = [];
  const rawOverlapDetails = [];

  for (const rel of REFERENCE_CORPORA) {
    const file = path.join(ROOT, rel);
    const rows = parseJsonlFile(file);
    const otherNormalized = new Set();
    const otherRaw = new Set();
    for (const row of rows) {
      if (typeof row.text !== 'string') continue;
      otherNormalized.add(sha256(normalize(row.text)));
      otherRaw.add(sha256(row.text));
    }
    let normalizedOverlap = 0;
    for (const hash of ml.normalized) {
      if (otherNormalized.has(hash)) normalizedOverlap++;
    }
    let rawOverlap = 0;
    for (const hash of ml.raw) {
      if (otherRaw.has(hash)) rawOverlap++;
    }
    checks.push({ label: rel, mode: 'normalized+raw', overlap: normalizedOverlap + rawOverlap });
    if (normalizedOverlap > 0) normalizedOverlapDetails.push(`${rel}: ${normalizedOverlap} normalized`);
    if (rawOverlap > 0) rawOverlapDetails.push(`${rel}: ${rawOverlap} raw`);
  }

  for (const entry of OPTIONAL_GENERATED_REFERENCES) {
    const corpusPath = path.join(ROOT, entry.corpus);
    const manifestPath = path.join(ROOT, entry.manifest);
    if (fs.existsSync(corpusPath)) {
      const rows = parseJsonlFile(corpusPath);
      const otherNormalized = new Set();
      const otherRaw = new Set();
      for (const row of rows) {
        if (typeof row.text !== 'string') continue;
        otherNormalized.add(sha256(normalize(row.text)));
        otherRaw.add(sha256(row.text));
      }
      let normalizedOverlap = 0;
      for (const hash of ml.normalized) {
        if (otherNormalized.has(hash)) normalizedOverlap++;
      }
      let rawOverlap = 0;
      for (const hash of ml.raw) {
        if (otherRaw.has(hash)) rawOverlap++;
      }
      checks.push({ label: entry.corpus, mode: 'normalized+raw', overlap: normalizedOverlap + rawOverlap });
      if (normalizedOverlap > 0) normalizedOverlapDetails.push(`${entry.corpus}: ${normalizedOverlap} normalized`);
      if (rawOverlap > 0) rawOverlapDetails.push(`${entry.corpus}: ${rawOverlap} raw`);
    } else {
      const otherRaw = new Set();
      for (const entryRow of parseJsonlFile(manifestPath)) {
        if (typeof entryRow.sha256 === 'string') otherRaw.add(entryRow.sha256);
      }
      let rawOverlap = 0;
      for (const hash of ml.raw) {
        if (otherRaw.has(hash)) rawOverlap++;
      }
      checks.push({
        label: `${entry.corpus} (manifest raw fallback)`,
        mode: 'raw-only',
        overlap: rawOverlap,
      });
      if (rawOverlap > 0) rawOverlapDetails.push(`${entry.corpus} manifest: ${rawOverlap} raw`);
    }
  }

  const totalOverlap = checks.reduce((sum, check) => sum + check.overlap, 0);
  for (const check of checks) {
    console.log(`${check.overlap === 0 ? 'ok' : 'FAIL'} ${check.mode} ${check.label}: ${check.overlap}`);
  }
  if (totalOverlap > 0) {
    console.error('Leakage detected (hash counts only):', [...normalizedOverlapDetails, ...rawOverlapDetails].join('; '));
    process.exit(1);
  }
  console.log(
    `Leakage check passed: ${manifest.length} ML rows (${ml.source}) checked against `
    + `${checks.length} reference corpora, 0 overlaps.`
  );
}

try {
  main();
} catch (err) {
  console.error(err.message || err);
  process.exit(1);
}
