export function csv(rows) {
  const keys = [...new Set(rows.flatMap(Object.keys))].filter(k => k !== 'snapshot');
  const cell = value => {
    let text = String(value ?? '');
    if (/^[\s\t\r]*[=+@-]|^[\t\r|]/.test(text)) text = "'" + text;
    return '"' + text.replaceAll('"', '""') + '"';
  };
  return [keys.map(cell).join(','), ...rows.map(r => keys.map(k => cell(r[k])).join(','))].join('\r\n');
}
export function saveBlob(blob, name) {
  const url = URL.createObjectURL(blob),
    link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
}
