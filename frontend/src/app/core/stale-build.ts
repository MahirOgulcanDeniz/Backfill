import { NavigationError } from '@angular/router';

const STORAGE_KEY = 'backfill.reloaded-at';
const RETRY_AFTER_MS = 60_000;

// A tab opened before a deploy asks for files that are gone. Reload once to get the new build,
// but not in a loop if the file is really missing.
export function reloadStaleBuild(error: NavigationError): void {
  const isMissingFile = /dynamically imported module|module script/i.test(String(error.error));
  const lastReload = Number(sessionStorage.getItem(STORAGE_KEY));
  if (isMissingFile && Date.now() - lastReload > RETRY_AFTER_MS) {
    sessionStorage.setItem(STORAGE_KEY, String(Date.now()));
    location.assign(error.url);
  }
}
