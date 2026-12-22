export const COMPANY_SORT_OPTIONS = [
  { value: 'companyName,asc', label: 'Company Name (A-Z)' },
  { value: 'companyName,desc', label: 'Company Name (Z-A)' },
  { value: 'createdAt,desc', label: 'Recently Added' },
  { value: 'createdAt,asc', label: 'Oldest Companies' },
];

export const INITIAL_ANALYTICS_FILTERS = {
  graduationYear: '',
  branch: '',
  companyId: '',
  driveId: '',
  dateFrom: '',
  dateTo: '',
};

export function validateAnalyticsFilterForm(filters = {}) {
  const errors = {};
  const gradRaw = String(filters.graduationYear ?? '').trim();
  if (gradRaw) {
    if (!/^\d{4}$/.test(gradRaw)) {
      errors.graduationYear = 'Graduation year must be a 4-digit year';
    } else {
      const yr = Number.parseInt(gradRaw, 10);
      if (yr < 1950 || yr > 2100) {
        errors.graduationYear = 'Graduation year must be between 1950 and 2100';
      }
    }
  }

  if (filters.dateFrom && filters.dateTo && filters.dateFrom > filters.dateTo) {
    errors.dateRange = 'Date From cannot be after Date To';
  }

  return errors;
}

export function buildAnalyticsQueryParams(filters = {}) {
  const params = {};

  const gradRaw = String(filters.graduationYear ?? '').trim();
  if (gradRaw && /^\d{4}$/.test(gradRaw)) {
    params.graduationYear = Number.parseInt(gradRaw, 10);
  }

  const branchRaw = String(filters.branch ?? '').trim();
  if (branchRaw) {
    params.branch = branchRaw;
  }

  const companyId = Number.parseInt(String(filters.companyId ?? ''), 10);
  if (Number.isInteger(companyId) && companyId > 0) {
    params.companyId = companyId;
  }

  const driveId = Number.parseInt(String(filters.driveId ?? ''), 10);
  if (Number.isInteger(driveId) && driveId > 0) {
    params.driveId = driveId;
  }

  if (filters.dateFrom) {
    params.dateFrom = `${filters.dateFrom}T00:00:00`;
  }
  if (filters.dateTo) {
    params.dateTo = `${filters.dateTo}T23:59:59`;
  }

  return params;
}

export function hasActiveAnalyticsFilter(filters = {}) {
  return Boolean(
    String(filters.graduationYear ?? '').trim() ||
      String(filters.branch ?? '').trim() ||
      String(filters.companyId ?? '').trim() ||
      String(filters.driveId ?? '').trim() ||
      filters.dateFrom ||
      filters.dateTo
  );
}

export function formatCount(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return '0';
  }
  return new Intl.NumberFormat('en-IN').format(Number(value));
}

export function formatPercentage(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return '0.00%';
  }
  return `${Number(value).toFixed(2)}%`;
}

export function calculateRatioPercentage(numerator, denominator) {
  const num = Number(numerator || 0);
  const den = Number(denominator || 0);
  if (num <= 0 || den <= 0) return 0;
  return Number(((num * 100) / den).toFixed(2));
}

export function formatLpa(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return '0.00 LPA';
  }
  return `${Number(value).toFixed(2)} LPA`;
}

export function escapeCsvCell(value) {
  if (value === null || value === undefined) return '';
  let text = String(value);
  if (typeof value === 'string' && /^[=+\-@\t\r]/.test(text)) {
    text = `'${text}`;
  }
  if (/[",\n\r]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`;
  }
  return text;
}

function appendCsvSection(lines, title, headers, rows) {
  lines.push(escapeCsvCell(title));
  lines.push(headers.map(escapeCsvCell).join(','));
  if (!rows || rows.length === 0) {
    lines.push(escapeCsvCell('No records available'));
  } else {
    rows.forEach((row) => {
      lines.push(row.map(escapeCsvCell).join(','));
    });
  }
  lines.push('');
}

export function buildAnalyticsReportCsv({
  filters = {},
  placement,
  dashboard,
  companyAnalyticsRows = [],
  packages,
  applications,
  trends = [],
  exportedAt = new Date().toISOString(),
}) {
  const lines = [];

  appendCsvSection(
    lines,
    'REPORT METADATA & APPLIED FILTERS',
    ['Field', 'Value'],
    [
      ['Generated At', exportedAt],
      ['Graduation Year', filters.graduationYear || 'All'],
      ['Branch', filters.branch || 'All'],
      ['Company ID', filters.companyId || 'All'],
      ['Drive ID', filters.driveId || 'All'],
      ['Date From', filters.dateFrom || 'Unbounded'],
      ['Date To', filters.dateTo || 'Unbounded'],
    ]
  );

  if (placement) {
    appendCsvSection(
      lines,
      'PLACEMENT OVERVIEW SUMMARY',
      [
        'Registered Students',
        'Eligible Students',
        'Placed Students',
        'Unplaced Students',
        'Opted Out Students',
        'Overall Placement %',
      ],
      [
        [
          placement.totalRegisteredStudents ?? 0,
          placement.totalEligibleStudents ?? 0,
          placement.placedStudents ?? 0,
          placement.unplacedStudents ?? 0,
          placement.optedOutStudents ?? 0,
          formatPercentage(placement.overallPlacementPercentage),
        ],
      ]
    );

    appendCsvSection(
      lines,
      'BRANCH-WISE PLACEMENT STATISTICS',
      ['Branch', 'Total Students', 'Eligible', 'Placed', 'Unplaced', 'Opted Out', 'Placement %'],
      (placement.branchWisePlacement || []).map((row) => [
        row.branch || 'Unspecified',
        row.totalStudents ?? 0,
        row.eligibleStudents ?? 0,
        row.placedStudents ?? 0,
        row.unplacedStudents ?? 0,
        row.optedOutStudents ?? 0,
        formatPercentage(row.placementPercentage),
      ])
    );

    appendCsvSection(
      lines,
      'GRADUATION-YEAR PLACEMENT STATISTICS',
      ['Graduation Year', 'Total Students', 'Eligible', 'Placed', 'Unplaced', 'Opted Out', 'Placement %'],
      (placement.graduationYearWisePlacement || []).map((row) => [
        row.graduationYear ?? 'Unspecified',
        row.totalStudents ?? 0,
        row.eligibleStudents ?? 0,
        row.placedStudents ?? 0,
        row.unplacedStudents ?? 0,
        row.optedOutStudents ?? 0,
        formatPercentage(row.placementPercentage),
      ])
    );
  }

  if (dashboard?.companyStatistics) {
    const cs = dashboard.companyStatistics;
    appendCsvSection(
      lines,
      'SYSTEM-WIDE PARTNER COMPANY VERIFICATION COUNTS (UNFILTERED)',
      ['Total Companies', 'Verified Companies', 'Pending Verification', 'Rejected Companies'],
      [
        [
          cs.totalCompanies ?? 0,
          cs.verifiedCompanies ?? 0,
          cs.pendingVerificationCompanies ?? 0,
          cs.rejectedCompanies ?? 0,
        ],
      ]
    );
  }

  appendCsvSection(
    lines,
    'COMPANY RECRUITMENT FUNNEL ANALYTICS (LOADED ROWS)',
    [
      'Company ID',
      'Company Name',
      'Applications Received',
      'Shortlisted Candidates',
      'Selected Candidates',
      'Offers Issued',
      'Offers Accepted',
      'Hiring Conversion Rate %',
    ],
    companyAnalyticsRows.map((c) => [
      c.companyId,
      c.companyName,
      c.applicationsReceived ?? 0,
      c.shortlistedCandidates ?? 0,
      c.selectedCandidates ?? 0,
      c.offersIssued ?? 0,
      c.offersAccepted ?? 0,
      formatPercentage(c.hiringConversionRate),
    ])
  );

  if (packages) {
    appendCsvSection(
      lines,
      'PACKAGE ANALYTICS SUMMARY',
      [
        'Placed Students With Package',
        'Accepted Offers Count',
        'Highest CTC (LPA)',
        'Median CTC (LPA)',
        'Average CTC (LPA)',
        'Lowest CTC (LPA)',
      ],
      [
        [
          packages.placedStudentsWithPackageCount ?? 0,
          packages.acceptedOffersCount ?? 0,
          Number(packages.highestCtcLpa ?? 0).toFixed(2),
          Number(packages.medianCtcLpa ?? 0).toFixed(2),
          Number(packages.averageCtcLpa ?? 0).toFixed(2),
          Number(packages.lowestCtcLpa ?? 0).toFixed(2),
        ],
      ]
    );

    appendCsvSection(
      lines,
      'CTC DISTRIBUTION BUCKETS',
      ['CTC Range', 'Student Count'],
      (packages.ctcDistribution || []).map((b) => [b.rangeLabel, b.count ?? 0])
    );
  }

  if (applications) {
    appendCsvSection(
      lines,
      'APPLICATION STATUS SUMMARY',
      ['Total', 'Applied', 'Under Review', 'Shortlisted', 'Selected', 'Rejected', 'Withdrawn', 'Cancelled'],
      [
        [
          applications.totalApplications ?? 0,
          applications.applied ?? 0,
          applications.underReview ?? 0,
          applications.shortlisted ?? 0,
          applications.selected ?? 0,
          applications.rejected ?? 0,
          applications.withdrawn ?? 0,
          applications.cancelled ?? 0,
        ],
      ]
    );

    appendCsvSection(
      lines,
      'APPLICATION OUTCOMES BY BRANCH',
      ['Branch', 'Total Applications', 'Shortlisted', 'Selected', 'Rejected', 'Withdrawn', 'Cancelled'],
      (applications.branchBreakdown || []).map((b) => [
        b.branch || 'Unspecified',
        b.totalApplications ?? 0,
        b.shortlisted ?? 0,
        b.selected ?? 0,
        b.rejected ?? 0,
        b.withdrawn ?? 0,
        b.cancelled ?? 0,
      ])
    );

    appendCsvSection(
      lines,
      'APPLICATION OUTCOMES BY COMPANY',
      ['Company ID', 'Company Name', 'Total Applications', 'Shortlisted', 'Selected', 'Rejected', 'Withdrawn', 'Cancelled'],
      (applications.companyBreakdown || []).map((c) => [
        c.companyId,
        c.companyName,
        c.totalApplications ?? 0,
        c.shortlisted ?? 0,
        c.selected ?? 0,
        c.rejected ?? 0,
        c.withdrawn ?? 0,
        c.cancelled ?? 0,
      ])
    );
  }

  appendCsvSection(
    lines,
    'MONTHLY RECRUITMENT TRENDS',
    [
      'Month',
      'Applications Received',
      'Interviews Conducted',
      'Offers Issued',
      'Offers Accepted',
      'Students Placed',
    ],
    trends.map((t) => [
      t.yearMonth,
      t.applicationsReceived ?? 0,
      t.interviewsConducted ?? 0,
      t.offersIssued ?? 0,
      t.offersAccepted ?? 0,
      t.studentsPlaced ?? 0,
    ])
  );

  return lines.join('\n');
}

export function downloadCsvFile(csvText, filename) {
  const blob = new Blob([csvText], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
