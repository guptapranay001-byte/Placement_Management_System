export const MAX_RESUME_SIZE_BYTES = 5 * 1024 * 1024;
export const MAX_RESUME_SIZE_LABEL = '5 MB';

export function formatFileSize(bytes) {
  if (bytes === null || bytes === undefined || Number.isNaN(Number(bytes))) {
    return 'N/A';
  }
  const value = Number(bytes);
  if (value < 1024) {
    return `${value} B`;
  }
  if (value < 1024 * 1024) {
    return `${Number((value / 1024).toFixed(1))} KB`;
  }
  return `${Number((value / (1024 * 1024)).toFixed(2))} MB`;
}

export async function validatePdfFile(file) {
  if (!file) {
    return { valid: false, error: 'Please select a PDF file to upload.' };
  }
  if (file.size <= 0) {
    return { valid: false, error: 'The selected file is empty.' };
  }

  const filename = (file.name || '').toLowerCase();
  if (!filename.endsWith('.pdf')) {
    return { valid: false, error: 'Only PDF (.pdf) resume files are allowed.' };
  }

  const mimeType = (file.type || '').toLowerCase();
  if (mimeType && mimeType !== 'application/pdf') {
    return { valid: false, error: 'Invalid file type. Only application/pdf files are allowed.' };
  }

  if (file.size > MAX_RESUME_SIZE_BYTES) {
    return {
      valid: false,
      error: `Resume file exceeds the maximum allowed size of ${MAX_RESUME_SIZE_LABEL}.`,
    };
  }

  // Mirror backend header check (%PDF-1. or %PDF-2.) when slice is supported in the browser
  if (typeof file.slice === 'function') {
    try {
      const headerBuffer = await file.slice(0, 8).arrayBuffer();
      const headerBytes = new Uint8Array(headerBuffer);
      const headerText = String.fromCharCode(...headerBytes);
      const validHeader =
        headerText.startsWith('%PDF-1.') || headerText.startsWith('%PDF-2.');
      if (!validHeader) {
        return {
          valid: false,
          error: 'Selected file content is not a valid PDF document.',
        };
      }
    } catch {
      // Allow backend validation to inspect bytes if browser file slicing fails
    }
  }

  return { valid: true, error: '' };
}

export function extractDownloadFilename(headers, fallbackFilename = 'resume.pdf') {
  const rawHeader = headers?.['content-disposition'] || headers?.['Content-Disposition'];
  if (!rawHeader) {
    return fallbackFilename;
  }

  const utf8Match = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(rawHeader);
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1].trim()).replace(/[\\/]/g, '_');
    } catch {
      // Fall through to standard filename match
    }
  }

  const plainMatch = /filename\s*=\s*"?([^";]+)"?/i.exec(rawHeader);
  if (plainMatch?.[1]) {
    return plainMatch[1].trim().replace(/[\\/]/g, '_');
  }

  return fallbackFilename;
}

export function triggerBlobDownload(blob, filename = 'resume.pdf') {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.style.display = 'none';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  setTimeout(() => {
    URL.revokeObjectURL(url);
  }, 1000);
}
