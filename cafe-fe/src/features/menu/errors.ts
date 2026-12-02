import { ApiRequestError } from '../../services/http';

export function isShownError(error: unknown): error is Error {
  return error instanceof Error && !(error instanceof ApiRequestError && error.isAborted);
}
export function isNotFound(error: unknown) {
  return error instanceof ApiRequestError && error.status === 404;
}
