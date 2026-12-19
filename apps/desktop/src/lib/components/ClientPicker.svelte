<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<script lang="ts">
  import Modal from './Modal.svelte';
  import { ui } from '$lib/state/ui.svelte';
  import { download, openInClient, sendToDevice } from '$lib/actions';
  import { torrentClients, isTauri } from '$lib/platform';
  let clients = $state<string[]>([]);
  $effect(() => {
    if (ui.chooseClient)
      void torrentClients()
        .then((list) => (clients = list))
        .catch(() => (clients = []));
  });
  function choose(target: string) {
    const result = ui.chooseClient;
    ui.chooseClient = null;
    if (!result) return;
    if (target === 'builtin') void download(result, { builtin: true });
    else if (target === 'device') void sendToDevice(result);
    else void openInClient(result, target === 'system' ? undefined : target);
  }
</script>

<Modal open={!!ui.chooseClient} title="Download with" onclose={() => (ui.chooseClient = null)}>
  <div class="grid gap-2">
    <button class="btn-primary" onclick={() => choose('builtin')}>Hashlark</button>
    {#each clients as client}<button class="btn-outline" onclick={() => choose(client)}>
        {client}
      </button>{/each}
    <button class="btn-outline" onclick={() => choose('system')}>System default torrent app</button>
    {#if isTauri()}<button class="btn-outline" onclick={() => choose('device')}>
        Send to a paired device
      </button>{/if}
  </div>
</Modal>
