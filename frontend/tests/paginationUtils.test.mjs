import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { fetchAllPages, MAX_BACKEND_PAGE_SIZE } from '../src/utils/paginationUtils.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_SRC = path.resolve(__dirname, '../src');

test('PT-004: fetchAllPages stops after 1 request when dataset has <= 100 records', async () => {
  const calls = [];
  const smallItems = Array.from({ length: 42 }, (_, i) => ({ id: i + 1 }));

  const result = await fetchAllPages(async (params) => {
    calls.push(params);
    return {
      content: smallItems,
      page: 0,
      size: params.size,
      totalElements: 42,
      totalPages: 1,
      last: true,
    };
  }, { status: 'SELECTED' });

  assert.equal(calls.length, 1);
  assert.deepEqual(calls[0], { status: 'SELECTED', page: 0, size: MAX_BACKEND_PAGE_SIZE });
  assert.equal(result.length, 42);
});

test('PT-004: fetchAllPages retrieves all records across multiple pages for datasets > 100 (e.g., 235 bulk attendance applicants)', async () => {
  const dataset = Array.from({ length: 235 }, (_, i) => ({
    id: i + 1,
    studentName: `Student ${i + 1}`,
  }));
  const calls = [];

  const result = await fetchAllPages(
    async (params) => {
      calls.push(params);
      assert.ok(params.size <= MAX_BACKEND_PAGE_SIZE, 'Page size must never exceed 100');
      const start = params.page * params.size;
      const end = Math.min(start + params.size, dataset.length);
      const content = dataset.slice(start, end);
      const totalPages = Math.ceil(dataset.length / params.size);
      return {
        content,
        page: params.page,
        size: params.size,
        totalElements: dataset.length,
        totalPages,
        last: params.page >= totalPages - 1,
      };
    },
    { sort: 'companyName,asc' },
    { pageSize: 200 }
  );

  assert.equal(calls.length, 3);
  assert.deepEqual(calls.map((c) => ({ page: c.page, size: c.size, sort: c.sort })), [
    { page: 0, size: 100, sort: 'companyName,asc' },
    { page: 1, size: 100, sort: 'companyName,asc' },
    { page: 2, size: 100, sort: 'companyName,asc' },
  ]);
  assert.equal(result.length, 235);
  assert.equal(result[0].id, 1);
  assert.equal(result[234].id, 235);
});

test('PT-004: fetchAllPages throws descriptive error instead of returning partial data when totalPages exceeds maxPages (50)', async () => {
  let calls = 0;
  await assert.rejects(
    () =>
      fetchAllPages(async (params) => {
        calls += 1;
        return {
          content: [{ id: 1 }],
          page: params.page,
          size: params.size,
          totalElements: 5100,
          totalPages: 51,
          last: false,
        };
      }),
    /Incomplete pagination.*51.*50/
  );
  assert.equal(calls, 1);
});

test('PT-004: fetchAllPages throws descriptive error when custom maxPages is exceeded without totalPages', async () => {
  let calls = 0;
  await assert.rejects(
    () =>
      fetchAllPages(
        async (params) => {
          calls += 1;
          return {
            content: [{ id: params.page + 1 }],
            page: params.page,
            size: params.size,
            last: false,
          };
        },
        {},
        { maxPages: 3 }
      ),
    /Incomplete pagination.*3 pages/
  );
  assert.equal(calls, 3);
});

test('PT-004: no frontend source file hardcodes a page size greater than 100', () => {
  const files = [];
  const walk = (dir) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const fullPath = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        walk(fullPath);
      } else if (entry.name.endsWith('.js') || entry.name.endsWith('.jsx')) {
        files.push(fullPath);
      }
    }
  };
  walk(FRONTEND_SRC);

  const violations = [];
  const sizeLiteralRegex = /\bsize\s*:\s*(\d+)/g;
  for (const file of files) {
    const content = fs.readFileSync(file, 'utf8');
    let match;
    while ((match = sizeLiteralRegex.exec(content)) !== null) {
      const value = Number(match[1]);
      if (value > MAX_BACKEND_PAGE_SIZE) {
        violations.push(`${path.relative(FRONTEND_SRC, file)} -> size: ${value}`);
      }
    }
  }

  assert.deepEqual(violations, []);
});
