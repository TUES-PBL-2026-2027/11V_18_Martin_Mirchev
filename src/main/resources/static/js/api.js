/**
 * Shared helpers for talking to the backend and for showing messages.
 *
 * Every failed request, whether the server answered with an error or did not answer at all,
 * becomes an ApiError whose message can be shown to the user as it is.
 */

export class ApiError extends Error {
  /**
   * @param {number} status HTTP status, or 0 when the server could not be reached
   * @param {string} message readable message (from the server's JSON error body when there is one)
   * @param {string[]} details invalid fields, for example "name: Името на отбора е задължително."
   */
  constructor(status, message, details = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details;
  }
}

export function apiGet(path) {
  return request('GET', path);
}

export function apiPost(path, body) {
  return request('POST', path, body);
}

async function request(method, path, body) {
  const options = { method, headers: { Accept: 'application/json' } };
  if (body !== undefined) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(path, options);
  } catch {
    throw new ApiError(0, 'Няма връзка със сървъра. Провери дали приложението работи.');
  }

  const data = await readJson(response);
  if (!response.ok) {
    // The backend always sends { status, error, message, details } on error.
    throw new ApiError(response.status, data?.message ?? `Сървърът върна грешка ${response.status}.`,
      data?.details ?? []);
  }
  return data;
}

async function readJson(response) {
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

/**
 * Shows an error and, if there are any, the invalid fields.
 * Only textContent is used, so text from the server is never interpreted as HTML.
 */
export function showError(element, error) {
  if (!(error instanceof ApiError)) {
    console.error(error);
  }
  const message = error instanceof ApiError ? error.message : 'Неочаквана грешка в страницата.';
  const details = error instanceof ApiError ? error.details : [];

  element.replaceChildren(document.createTextNode(message));
  if (details.length > 0) {
    const list = document.createElement('ul');
    for (const detail of details) {
      const item = document.createElement('li');
      item.textContent = detail;
      list.append(item);
    }
    element.append(list);
  }
  element.className = 'message message-error';
  element.hidden = false;
}

export function showSuccess(element, text) {
  element.replaceChildren(document.createTextNode(text));
  element.className = 'message message-success';
  element.hidden = false;
}

export function hideMessage(element) {
  element.hidden = true;
  element.replaceChildren();
}

/** Disables every field and button of a form while its request is pending, so it cannot be sent twice. */
export function setBusy(form, busy) {
  for (const field of form.elements) {
    field.disabled = busy;
  }
}
