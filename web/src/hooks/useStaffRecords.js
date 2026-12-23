import { useState, useEffect } from "react";
import { useSession } from "../context/SessionContext.jsx";
export function useRecords(path) {
  const {
      call
    } = useSession(),
    [offset, setOffset] = useState(0),
    [version, refresh] = useState(0),
    [data, setData] = useState({
      rows: null,
      error: ''
    });
  useEffect(() => {
    const c = new AbortController();
    let live = true;
    setData({
      rows: null,
      error: ''
    });
    call(path + (path.includes('?') ? '&' : '?') + 'limit=50&offset=' + offset, {
      signal: c.signal
    }).then(rows => {
      if (live) setData({
        rows,
        error: ''
      });
    }).catch(e => {
      if (live && !c.signal.aborted) setData({
        rows: null,
        error: e.message
      });
    });
    return () => {
      live = false;
      c.abort();
    };
  }, [call, path, offset, version]);
  return {
    ...data,
    offset,
    setOffset,
    reload: () => refresh(v => v + 1)
  };
}
