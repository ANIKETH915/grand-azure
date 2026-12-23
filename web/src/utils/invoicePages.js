export const bytesOf = (base64) => Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));

/**
 * The hotel's invoice PDF holds one finished JPEG per page. Taking those out shows the real document on every
 * device: the site's security rules do not allow a PDF frame, and phones cannot show one inside a page.
 * Returns an empty list for a PDF made any other way, which can still be downloaded.
 */
export function pagesOf(bytes) {
  // One character per byte, so positions in the text are positions in the file.
  let text = "";
  for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  const pages = [];
  const object = /<<[^<>]*\/Filter \/DCTDecode[^<>]*\/Length (\d+)[^<>]*>>\s*?stream\r?\n/g;
  for (let m; (m = object.exec(text)); ) {
    const end = object.lastIndex + Number(m[1]);
    const page = bytes.slice(object.lastIndex, end);
    if (page[0] !== 0xff || page[1] !== 0xd8) return [];
    pages.push(page);
    object.lastIndex = end;
  }
  const count = Number(/\/Type \/Pages \/Count (\d+)/.exec(text)?.[1]);
  return pages.length === count ? pages : [];
}
