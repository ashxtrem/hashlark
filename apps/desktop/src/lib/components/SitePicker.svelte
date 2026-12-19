<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<script lang="ts">
  import { untrack } from 'svelte';
  import { app } from '$lib/state/app.svelte';
  import { providers } from '$lib/state/providers.svelte';
  import { ui } from '$lib/state/ui.svelte';
  import { errorMessage, toasts } from '$lib/state/toasts.svelte';
  import { CATEGORY_LABELS } from '$lib/format';
  import type { Schemas } from '$lib/api/client';
  import { address, matches, feedAddress, setupLink, shareLink } from '$lib/setup';
  import SetupQr from './SetupQr.svelte';
  import AddProviderDialog from './AddProviderDialog.svelte';
  import Modal from './Modal.svelte';
  import RepositoriesPanel from './RepositoriesPanel.svelte';

  let query = $state('');
  let category = $state('');
  let selected = $state<string[]>([]);
  let busy = $state(false);
  let qr = $state<string | null>(null);
  let pack = $state('');
  let packOpen = $state(false);
  let preview = $state<Schemas['RepoPreview'] | null>(null);
  let revision = $state(0);
  let feed = $state<{ url: string; name: string; key: string | null; definition?: boolean } | null>(null);
  let visible = $derived(
    providers.list.filter(
      (p) =>
        matches(p, query) && (!category || !p.categories.length || p.categories.some((c) => c === category)),
    ),
  );
  let results = $state<string[]>([]);
  let suggested = $state<string[]>([]);
  let error = $state('');

  $effect(() => {
    const link = ui.setup;
    if (link && providers.loaded && !busy)
      untrack(() => {
        ui.setup = '';
        accept(link);
      });
  });

  function showQr(link: string) {
    if (!link) return toasts.error('Use a public link without a password, key or query.');
    qr = link;
  }
  function review(value: string, ids: string[] = []) {
    const parsed = setupLink(value);
    pack = parsed?.url ?? value;
    suggested = parsed?.ids ?? ids;
    preview = null;
    packOpen = true;
    error = '';
  }
  function accept(raw: string) {
    qr = null;
    const link = setupLink(raw);
    category = '';
    results = [];
    selected = [];
    if (link?.type === 'repo') return review(link.url, link.ids);
    if (link?.type === 'sites' && link.ids.length) {
      query = '';
      selected = providers.list.filter((p) => link.ids.includes(p.id)).map((p) => p.id);
      if (selected.length < new Set(link.ids).size)
        results = ['Some sites are missing. Import their site pack first.'];
      return;
    }
    const value = link?.url ?? raw.trim();
    const parsed = feedAddress(value);
    if (parsed && (parsed.name || link?.type === 'feed')) {
      feed = { ...parsed, name: parsed.name || address(parsed.url)!.hostname };
    } else if (/\/index\.json$/i.test(value)) review(value);
    else if (address(value)) query = address(value)!.hostname;
    else toasts.error('Use a website address or a Hashlark setup link.');
  }

  async function inspect() {
    busy = true;
    error = '';
    try {
      const link = setupLink(pack);
      if (link) suggested = link.ids;
      const next = await app.client.previewRepo(link?.url ?? pack.trim());
      if (next.exists) {
        const repo = (await app.client.repos()).find((r) => r.url === next.url);
        if (!repo || repo.fingerprint !== next.fingerprint)
          throw new Error('Publisher changed. Check the pack address.');
        packOpen = false;
        query = '';
        category = '';
        selected = providers.list
          .filter(
            (p) =>
              p.source.type === 'definition' &&
              p.source.repo_id === repo.id &&
              (!suggested.length || suggested.includes(p.id)),
          )
          .map((p) => p.id);
        toasts.success('Pack already installed. Review the selected sites.');
      } else {
        preview = next;
        suggested = next.sites.filter((id) => suggested.includes(id));
      }
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function install() {
    if (!preview) return;
    busy = true;
    error = '';
    try {
      const approved = [...suggested];
      const { sync } = await app.client.addRepo(preview.url, preview.public_key);
      revision++;
      packOpen = false;
      category = '';
      query = '';
      await providers.load();
      await enable(
        sync.added.filter((id) => approved.includes(id)),
        sync.errors,
      );
      if (!approved.length) toasts.success('Pack added. Select sites to enable them.');
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function enable(ids: string[], errors: string[] = []) {
    busy = true;
    results = [...errors];
    try {
      for (const id of ids) {
        const site = providers.list.find((p) => p.id === id);
        if (!site) continue;
        try {
          if (!site.enabled) providers.put(await app.client.updateProvider(id, { enabled: true }));
          const report = await app.client.testProvider(id);
          results.push(site.name + (report.ok ? ' · Connected' : ' · Check Details and try again'));
        } catch (e) {
          results.push(site.name + ' · ' + errorMessage(e));
        }
      }
      await providers.load();
      selected = [];
    } finally {
      busy = false;
    }
  }
  async function share() {
    try {
      const sites = providers.list.filter((p) => (selected.length ? selected.includes(p.id) : p.enabled));
      if (!sites.length) return toasts.error('Select at least one site.');
      const first = sites[0]!.source;
      if (sites.length === 1 && first.type === 'torznab') return showQr(shareLink('feed', first.url));
      const repoId = first.type === 'definition' ? first.repo_id : null;
      const packOnly =
        repoId &&
        repoId !== 'builtin' &&
        sites.every((p) => p.source.type === 'definition' && p.source.repo_id === repoId);
      const repo = packOnly ? (await app.client.repos()).find((r) => r.id === repoId) : null;
      showQr(
        shareLink(
          repo ? 'repo' : 'sites',
          repo?.url ?? '',
          sites.map((p) => p.id),
        ),
      );
    } catch (e) {
      toasts.error(errorMessage(e));
    }
  }
</script>

<section class="card mb-6 space-y-3 p-4" aria-label="Site catalogue">
  <p class="text-sm text-muted">Find a site by name, paste a link or drag a page from your browser. Select sites to enable or share them.</p>
  <div class="flex flex-wrap gap-2">
    <input
      class="input min-w-0 flex-1"
      type="search"
      aria-label="Find a site"
      placeholder="Site name or website address"
      bind:value={query}
      onpaste={(e) => {
        const raw = e.clipboardData?.getData('text') ?? '';
        if (address(raw) || setupLink(raw)) {
          e.preventDefault();
          accept(raw);
        }
      }}
      onkeydown={(e) => {
        if (e.key === 'Enter' && (address(query) || setupLink(query))) accept(query);
      }}
    />
    <select class="input max-w-44" aria-label="Category" bind:value={category}>
      <option value="">All categories</option>
      {#each Object.entries(CATEGORY_LABELS) as [key, name]}<option value={key}>{name}</option>{/each}
    </select>
  </div>
  <div class="flex flex-wrap gap-2">
    <button class="btn-primary" onclick={() => review('')}>Add site pack</button>
    <button class="btn-outline" onclick={() => (qr = '')}>Scan QR</button>
    <button class="btn-outline" onclick={share}>Share QR</button>
    <button class="btn-outline" onclick={() => (feed = { url: '', name: '', key: '' })}>
      Connect Jackett / Prowlarr
    </button>
  </div>
  <div class="max-h-72 divide-y divide-line overflow-auto">
    {#each visible as site (site.id)}
      <label class="flex cursor-pointer items-center gap-3 py-3">
        <input type="checkbox" class="size-5" disabled={busy} checked={selected.includes(site.id)}
          onchange={e=>selected=e.currentTarget.checked?[...selected,site.id]:selected.filter(id=>id!==site.id)} />
        <span class="flex-1">
          {site.name}<span class="block text-xs text-muted">
            {site.categories.map((c) => CATEGORY_LABELS[c]).join(', ') || 'All categories'}
          </span>
        </span>
        <span class="text-sm text-muted">{site.enabled ? 'On' : 'Off'}</span>
      </label>
    {:else}
      <p class="py-3">
        No matching sites. Try another category, add a site pack or connect a server that supports this site.
      </p>
    {/each}
  </div>
  <div class="flex flex-wrap items-center gap-2">
    <button
      class="btn-outline"
      disabled={busy}
      onclick={() => (selected = selected.length ? [] : visible.map((p) => p.id))}
    >
      {selected.length ? 'Clear selection' : 'Select all shown'}
    </button>
    <button class="btn-primary" disabled={!selected.length || busy} onclick={() => enable(selected)}>
      {busy ? 'Checking…' : 'Enable and test'}
      {selected.length || ''}
    </button>
  </div>
  <div aria-live="polite">
    {#each results as line}<p class="text-sm">{line}</p>{/each}
  </div>
  <details class="text-sm">
    <summary class="cursor-pointer text-muted">Advanced and installed packs</summary>
    <button class="btn-ghost" onclick={() => (feed = { url: '', name: '', key: '', definition: true })}>
      Import a definition
    </button>
    <a class="btn-ghost" href="/editor">Write a definition</a>
    <RepositoriesPanel {revision} {review} share={(url) => showQr(shareLink('repo', url))} />
  </details>
</section>
{#if qr !== null}<SetupQr link={qr} onread={accept} onclose={() => (qr = null)} />{/if}
<Modal open={packOpen} title="Add site pack" required={busy} onclose={() => (packOpen = false)}>
  {#if preview}
    <h3 class="font-medium">{preview.name}</h3>
    <p class="break-all">{preview.url}</p>
    <p class="my-3">
      Only trust publishers you know. Check their signing key <code class="break-all">
        {preview.fingerprint}
      </code>.
    </p>
    <button class="btn-outline" disabled={busy} onclick={() => (suggested = suggested.length ? [] : preview!.sites)}>
      {suggested.length ? 'Clear selection' : 'Select all'}
    </button>
    <div class="my-2 max-h-64 overflow-auto">
      {#each preview.sites as id}<label class="flex items-center gap-3 py-2">
          <input type="checkbox" value={id} disabled={busy} bind:group={suggested} />{id}
        </label>{/each}
    </div>
    <p class="hint">Only selected sites will be enabled and tested. Other sites stay off.</p>
  {:else}
    <label>
      Site pack link<input class="input" placeholder="Paste the link you received" bind:value={pack} />
    </label>
  {/if}
  {#if error}<p role="alert" class="text-err">{error}</p>{/if}
  {#snippet actions()}
    <button class="btn-ghost" disabled={busy} onclick={() => (packOpen = false)}>Cancel</button>
    {#if preview}<button class="btn-primary" disabled={busy} onclick={install}>
        Trust and add {suggested.length || ''}
      </button>
    {:else}<button class="btn-primary" disabled={busy || !pack.trim()} onclick={inspect}>
        {busy ? 'Checking…' : 'Review sites'}
      </button>{/if}
  {/snippet}
</Modal>
{#if feed}<AddProviderDialog
    open
    definition={feed.definition}
    feed={feed.url}
    name={feed.name}
    apiKey={feed.key ?? ''}
    onclose={() => (feed = null)}
  />{/if}
