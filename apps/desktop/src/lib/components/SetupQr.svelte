<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<script lang="ts">
  import { onDestroy } from 'svelte';
  import Modal from './Modal.svelte';
  import { copyText } from '$lib/platform';
  import { toasts } from '$lib/state/toasts.svelte';
  let { link, onread, onclose }: { link: string; onread: (value: string) => void; onclose: () => void } =
    $props();
  let code = $state('');
  let issue = $state('');
  let video = $state<HTMLVideoElement>()!;
  let stream: MediaStream | undefined;
  let stopped = false;
  let timer: ReturnType<typeof setTimeout>;
  const canvas = document.createElement('canvas');
  const context = canvas.getContext('2d', { willReadFrequently: true })!;

  $effect(() => {
    if (link)
      import('qrcode')
        .then((q) => q.toDataURL(link, { width: 360 }))
        .then((src) => (code = src))
        .catch(() => (issue = 'Too many sites for one code. Copy the link or select fewer sites.'));
  });
  onDestroy(() => {
    stopped = true;
    clearTimeout(timer);
    stream?.getTracks().forEach((t) => t.stop());
  });
  async function read(source: CanvasImageSource, w: number, h: number) {
    const decode = (await import('jsqr')).default;
    if (stopped || !w || !h) return false;
    const scale = Math.min(1, 1400 / Math.max(w, h));
    canvas.width = w * scale;
    canvas.height = h * scale;
    context.drawImage(source, 0, 0, canvas.width, canvas.height);
    const result = decode(
      context.getImageData(0, 0, canvas.width, canvas.height).data,
      canvas.width,
      canvas.height,
    );
    if (result?.data) {
      onread(result.data);
      return true;
    }
    return false;
  }
  async function start() {
    try {
      if (stream) return;
      const live = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      if (stopped) {
        live.getTracks().forEach((t) => t.stop());
        return;
      }
      stream = live;
      video.srcObject = live;
      await video.play();
      async function check() {
        if (stopped) return;
        if (!(await read(video, video.videoWidth, video.videoHeight))) timer = setTimeout(check, 250);
      }
      await check();
    } catch {
      issue = 'Camera unavailable. Choose a saved QR image instead.';
    }
  }
  async function file(event: Event) {
    const f = (event.target as HTMLInputElement).files?.[0];
    if (!f) return;
    try {
      const img = await createImageBitmap(f);
      if (!(await read(img, img.width, img.height))) issue = 'No QR code found. Try a clearer image.';
      img.close();
    } catch {
      issue = 'Cannot read this picture.';
    }
  }
</script>

<Modal open title={link ? 'Share setup' : 'Scan a setup code'} {onclose}>
  {#if link}
    {#if code}<img class="mx-auto w-full max-w-72" src={code} alt="Hashlark setup QR code" />{/if}
    <p class="my-3 break-all text-xs text-muted">{link}</p>
    <button
      class="btn-outline"
      onclick={async () => {
        await copyText(link);
        toasts.success('Link copied');
      }}
    >
      Copy link
    </button>
  {:else}
    <video bind:this={video} class="w-full rounded-lg" muted playsinline></video>
    <button class="btn-primary my-3" onclick={start}>Use camera</button>
    <label class="block">
      Choose a QR image<input class="input mt-2" type="file" accept="image/*" onchange={file} />
    </label>
  {/if}
  {#if issue}<p role="alert" class="text-err">{issue}</p>{/if}
</Modal>
