/**
 * Extracts message and field-level validationErrors matching backend ApiErrorResponse.
 */
export function parseApiError(error, fallbackMessage = 'An unexpected error occurred') {
  const data = error?.response?.data;
  const status = error?.response?.status ?? null;

  if (!data || typeof data !== 'object' || data instanceof Blob) {
    return {
      status,
      message: error?.message && !data ? error.message : fallbackMessage,
      validationErrors: {},
    };
  }

  const rawValidationErrors = data.validationErrors;
  const validationErrors =
    rawValidationErrors && typeof rawValidationErrors === 'object' && !Array.isArray(rawValidationErrors)
      ? { ...rawValidationErrors }
      : {};

  return {
    status,
    message: data.message || data.error || fallbackMessage,
    validationErrors,
  };
}

/**
 * Extracts ApiErrorResponse details even when Axios received a JSON error wrapped in a Blob.
 */
export async function parseBlobApiError(error, fallbackMessage = 'Unable to process file request') {
  const blob = error?.response?.data;
  if (blob instanceof Blob && blob.type?.includes('application/json')) {
    try {
      const text = await blob.text();
      const parsedJson = JSON.parse(text);
      return parseApiError(
        {
          response: {
            status: error.response?.status,
            data: parsedJson,
          },
        },
        fallbackMessage
      );
    } catch {
      return {
        status: error?.response?.status ?? null,
        message: fallbackMessage,
        validationErrors: {},
      };
    }
  }
  return parseApiError(error, fallbackMessage);
}
