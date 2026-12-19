// SPDX-License-Identifier: GPL-3.0-or-later
import type { ProviderView } from './api/client';

export function address(value: string): URL | null {
  try {
    const u = new URL(value.trim());
    return ['https:', 'http:'].includes(u.protocol) && !u.username && !u.password ? u : null;
  } catch {
    return null;
  }
}

export function siteHost(text: string) {
  const raw = text.trim();
  const u = address(raw) ?? (raw.includes('.') ? address('https://' + raw) : null);
  return u?.hostname.toLowerCase().replace(/^www\./, '') ?? '';
}

export function matches(p: ProviderView, text: string) {
  const host = siteHost(text);
  if (!host)
    return [p.name, p.id, ...p.categories].join(' ').toLowerCase().includes(text.trim().toLowerCase());
  const links =
    p.source.type === 'definition'
      ? p.source.links
      : p.source.type === 'torznab'
        ? [p.source.url]
        : p.id === 'internet-archive'
          ? ['https://archive.org']
          : [];
  return links.some((link) => siteHost(link) === host);
}

export function feedAddress(text: string) {
  const u = address(text);
  if (!u) return null;
  const key = u.searchParams.get('apikey');
  u.searchParams.delete('apikey');
  u.hash = '';
  if (u.search) return null;
  if (u.port === '9117' && u.pathname === '/') u.pathname = '/api/v2.0/indexers/all/results/torznab/api';
  if (/\/torznab\/?$/i.test(u.pathname)) u.pathname = u.pathname.replace(/\/?$/, '/api');
  const name = /\/torznab\/api\/?$/i.test(u.pathname)
    ? 'Jackett'
    : /\/\d+\/api\/?$/.test(u.pathname)
      ? 'Prowlarr'
      : '';
  return { url: u.href, key, name };
}

export function setupLink(raw: string) {
  try {
    const link = new URL(raw.trim());
    if (link.protocol !== 'hashlark:' || !['sites', 'repo', 'feed'].includes(link.host) || raw.length > 8192)
      return null;
    const url = link.searchParams.get('url') ?? '';
    if ((url || link.host !== 'sites') && !address(url)) return null;
    const ids = link.searchParams.getAll('id').filter((id) => /^[a-zA-Z0-9._-]{1,128}$/.test(id));
    if (!ids.length && !url) return null;
    return { type: link.host, url, ids };
  } catch {
    return null;
  }
}

// Share identifiers and public addresses only. Never encode API keys or signed URLs.
export function shareLink(type: 'sites' | 'repo' | 'feed', url: string, ids: string[] = []) {
  const u = address(url);
  if (url && (!u || u.search || u.hash)) return '';
  const params = new URLSearchParams();
  if (url) params.set('url', url);
  ids.forEach((id) => params.append('id', id));
  return 'hashlark://' + type + '?' + params;
}
