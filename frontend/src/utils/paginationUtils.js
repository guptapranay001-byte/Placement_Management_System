export const MAX_BACKEND_PAGE_SIZE = 100;

/**
 * Fetches all pages from a paginated endpoint using page sizes <= 100.
 * Stops immediately on the first response when there is no next page,
 * avoiding extra HTTP requests for datasets containing 100 or fewer records.
 */
export async function fetchAllPages(
  fetchPage,
  params = {},
  { pageSize = MAX_BACKEND_PAGE_SIZE, maxPages = 50 } = {}
) {
  const safeSize = Math.min(
    Math.max(1, Number(pageSize) || MAX_BACKEND_PAGE_SIZE),
    MAX_BACKEND_PAGE_SIZE
  );

  const firstPage = await fetchPage({ ...params, page: 0, size: safeSize });
  if (!firstPage || !Array.isArray(firstPage.content)) {
    return [];
  }

  const allItems = [...firstPage.content];
  const reportedTotalPages =
    typeof firstPage.totalPages === 'number' && firstPage.totalPages >= 0
      ? firstPage.totalPages
      : null;

  const hasMorePages =
    firstPage.last === false ||
    (reportedTotalPages !== null && reportedTotalPages > 1);

  if (!hasMorePages || firstPage.content.length === 0) {
    return allItems;
  }

  const safeMaxPages = Math.max(1, Number(maxPages) || 50);

  if (reportedTotalPages !== null && reportedTotalPages > safeMaxPages) {
    throw new Error(
      `Incomplete pagination: totalPages (${reportedTotalPages}) exceeds maximum fetch limit (${safeMaxPages}).`
    );
  }

  const pageLimit =
    reportedTotalPages !== null ? reportedTotalPages : safeMaxPages;

  let reachedLastPage = false;
  for (let page = 1; page < pageLimit; page += 1) {
    const nextPage = await fetchPage({ ...params, page, size: safeSize });
    if (!nextPage || !Array.isArray(nextPage.content) || nextPage.content.length === 0) {
      reachedLastPage = true;
      break;
    }
    allItems.push(...nextPage.content);
    if (nextPage.last === true) {
      reachedLastPage = true;
      break;
    }
  }

  if (reportedTotalPages === null && !reachedLastPage) {
    throw new Error(
      `Incomplete pagination: reached maximum fetch limit (${safeMaxPages} pages) without reaching the final page.`
    );
  }

  return allItems;
}
