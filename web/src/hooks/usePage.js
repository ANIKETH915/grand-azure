import { useEffect, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
export function usePage(path, extraParams = {}) {
  const {
    call
  } = useSession();
  const [offset, setOffset] = useState(0),
    [version, bump] = useState(0),
    [result, setResult] = useState({
      key: '',
      rows: null,
      error: ''
    });
  const search = new URLSearchParams();
  Object.entries(extraParams || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== '') search.set(k, String(v).trim());
  });
  const extraQuery = search.toString();
  const key = path + '?limit=50&offset=' + offset + (extraQuery ? '&' + extraQuery : '') + '#' + version;
  useEffect(() => {
    setOffset(0);
  }, [path, extraQuery]);
  useEffect(() => {
    const c = new AbortController();
    let active = true;
    call(path + '?limit=50&offset=' + offset + (extraQuery ? '&' + extraQuery : ''), {
      signal: c.signal
    }).then(rows => {
      if (active) setResult({
        key,
        rows,
        error: ''
      });
    }).catch(e => {
      if (active && !c.signal.aborted) setResult({
        key,
        rows: null,
        error: e.message
      });
    });
    return () => {
      active = false;
      c.abort();
    };
  }, [call, path, offset, extraQuery, key]);
  return {
    rows: result.key === key ? result.rows : null,
    error: result.key === key ? result.error : '',
    offset,
    setOffset,
    reload: () => bump(v => v + 1)
  };
}
