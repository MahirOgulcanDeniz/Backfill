import { NavigationError } from '@angular/router';

const STORAGE_KEY = 'backfill.reloaded-at';
const RETRY_AFTER_MS = 60_000;

/**
 * After a deploy, a tab opened earlier asks for screen files that no longer exist. Loading the
 * target address from the server fetches the new build. Tried once a minute at most, so a file
 * that is really missing cannot cause a reload loop.
 */
export function reloadStaleBuild(error: NavigationError): void {
  const isMissingFile = /dynamically imported module|module script/i.test(String(error.error));
  const lastReload = Number(sessionStorage.getItem(STORAGE_KEY));
  if (isMissingFile && Date.now() - lastReload > RETRY_AFTER_MS) {
    sessionStorage.setItem(STORAGE_KEY, String(Date.now()));
    location.assign(error.url);
  }
}
