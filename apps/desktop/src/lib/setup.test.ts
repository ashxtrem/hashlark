// SPDX-License-Identifier: GPL-3.0-or-later
import { expect, test } from 'vitest';
import type { ProviderView } from './api/client';
import { matches, feedAddress, setupLink, shareLink } from './setup';

const site = {
  id: 'demo',
  name: 'Public Media',
  categories: ['movies'],
  source: { type: 'definition', links: ['https://media.example/', 'https://mirror.example/'] },
} as ProviderView;

test('site search accepts names, categories, domains and shared mirror pages', () => {
  for (const query of ['Public', 'movie', 'MEDIA.example', 'https://www.mirror.example/details?q=abc']) {
    expect(matches(site, query)).toBe(true);
  }
  expect(matches(site, 'https://media.example.evil.test/')).toBe(false);
  expect(matches(site, 'https://media.example@unrelated.test')).toBe(false);
});

test('setup codes round trip without exposing credentials', () => {
  const ids = ['abc', 'def'];
  const url = 'https://packs.example/index.json';
  expect(setupLink(shareLink('repo', url, ids))).toEqual({ type: 'repo', url, ids });
  expect(setupLink(shareLink('sites', '', ids))?.ids).toEqual(ids);
  expect(setupLink('hashlark://repo?url=file:///etc/passwd')).toBeNull();
  expect(setupLink('hashlark://sites?id=../test')).toBeNull();
  for (const unsafe of [
    'https://a:b@example.org',
    'https://example.org/?apikey=secret',
    'http://example.org/#private',
  ]) {
    expect(shareLink('feed', unsafe)).toBe('');
  }
});

test('recognises server feeds and keeps API keys out of saved URLs', () => {
  expect(feedAddress('http://server:9117')?.url).toBe(
    'http://server:9117/api/v2.0/indexers/all/results/torznab/api',
  );
  expect(feedAddress('https://server/base/5/api?apikey=abc')).toEqual({
    name: 'Prowlarr',
    url: 'https://server/base/5/api',
    key: 'abc',
  });
  expect(feedAddress('file:///settings')).toBeNull();
});
