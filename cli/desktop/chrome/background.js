const HOST = 'com.relay.send';
const INLINE_LIMIT = 40 * 1024 * 1024;
const EXTENSIONS = {
  'image/jpeg': 'jpg',
  'image/png': 'png',
  'image/gif': 'gif',
  'image/webp': 'webp',
  'image/avif': 'avif',
  'image/svg+xml': 'svg',
  'image/bmp': 'bmp',
  'video/mp4': 'mp4',
  'video/webm': 'webm',
  'video/quicktime': 'mov',
  'audio/mpeg': 'mp3',
  'audio/ogg': 'ogg',
  'audio/wav': 'wav',
  'audio/mp4': 'm4a',
  'application/pdf': 'pdf',
  'application/zip': 'zip',
  'text/plain': 'txt',
};

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.removeAll(() => {
    chrome.contextMenus.create({ id: 'media', title: 'Enviar para o celular', contexts: ['image', 'video', 'audio'] });
    chrome.contextMenus.create({ id: 'link', title: 'Enviar link para o celular', contexts: ['link'] });
    chrome.contextMenus.create({ id: 'link-file', title: 'Baixar o link e enviar o arquivo para o celular', contexts: ['link'] });
    chrome.contextMenus.create({ id: 'selection', title: 'Enviar "%s" para o celular', contexts: ['selection'] });
    chrome.contextMenus.create({ id: 'page', title: 'Enviar esta página para o celular', contexts: ['page'] });
  });
});

chrome.contextMenus.onClicked.addListener((info, tab) => {
  handle(info, tab).catch((error) => alert(String(error?.message ?? error)));
});

async function handle(info, tab) {
  switch (info.menuItemId) {
    case 'media':
      return sendFile(info.srcUrl, info.mediaType);
    case 'link-file':
      return sendFile(info.linkUrl);
    case 'link':
      return sendNote(info.linkUrl);
    case 'selection':
      return sendNote(info.selectionText);
    case 'page':
      return sendNote(tab?.title ? `${tab.title}\n${info.pageUrl}` : info.pageUrl);
  }
}

function sendNote(text) {
  return callHost({ type: 'note', text });
}

async function sendFile(url, mediaType) {
  if (!url) throw new Error('Não encontrei o endereço do arquivo.');
  if (url.startsWith('blob:')) throw new Error('Esse arquivo só existe dentro da página e não pode ser enviado.');
  const response = await fetch(url, { credentials: 'include' }).catch(() => null);
  if (!response?.ok) return callHost({ type: 'url', url, name: nameFor(url, null, null, mediaType) });
  const mime = (response.headers.get('content-type') ?? '').split(';')[0].trim().toLowerCase();
  const name = nameFor(url, response.headers.get('content-disposition'), mime, mediaType);
  const length = Number(response.headers.get('content-length') ?? 0);
  if (length > INLINE_LIMIT) {
    response.body?.cancel();
    return callHost({ type: 'url', url, name });
  }
  const buffer = await response.arrayBuffer();
  if (buffer.byteLength > INLINE_LIMIT) return callHost({ type: 'url', url, name });
  return callHost({ type: 'file', name, data: toBase64(buffer) });
}

function nameFor(url, disposition, mime, mediaType) {
  let name = dispositionName(disposition);
  if (!name && !url.startsWith('data:')) {
    try {
      const segment = new URL(url).pathname.split('/').filter(Boolean).pop();
      if (segment) name = decodeURIComponent(segment);
    } catch {}
  }
  if (!name) name = { image: 'imagem', video: 'video', audio: 'audio' }[mediaType] ?? 'arquivo';
  const extension = EXTENSIONS[mime];
  if (extension && !/\.[a-z0-9]{2,5}$/i.test(name)) name = `${name}.${extension}`;
  return name;
}

function dispositionName(header) {
  if (!header) return null;
  const encoded = /filename\*\s*=\s*[^']*''([^;]+)/i.exec(header);
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1].trim().replace(/^"|"$/g, ''));
    } catch {}
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(header);
  return plain ? plain[1].trim() : null;
}

function toBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (let index = 0; index < bytes.length; index += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(index, index + 0x8000));
  }
  return btoa(binary);
}

function callHost(message) {
  return new Promise((resolve, reject) => {
    let answered = false;
    const port = chrome.runtime.connectNative(HOST);
    port.onMessage.addListener((reply) => {
      answered = true;
      port.disconnect();
      resolve(reply);
    });
    port.onDisconnect.addListener(() => {
      if (answered) return;
      const reason = chrome.runtime.lastError?.message ?? 'o Relay fechou sem responder';
      reject(new Error(/not found/i.test(reason) ? 'O Relay não está instalado neste computador. Rode cli/desktop/install.sh.' : reason));
    });
    port.postMessage(message);
  });
}

function alert(message) {
  chrome.notifications.create({ type: 'basic', iconUrl: 'icon.png', title: 'Falha ao enviar para o celular', message });
}
