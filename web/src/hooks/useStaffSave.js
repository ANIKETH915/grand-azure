import { useState, useRef } from "react";
import { useSession } from "../context/SessionContext.jsx";
export function useSave() {
  const {
      call
    } = useSession(),
    lock = useRef(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState(''),
    [message, setMessage] = useState('');
  return {
    busy,
    error,
    message,
    async run(path, method, body, success) {
      if (lock.current) return;
      lock.current = true;
      setBusy(true);
      setError('');
      setMessage('');
      try {
        await call(path, {
          method,
          body
        });
        success?.();
        setMessage('Saved successfully.');
      } catch (e) {
        setError(e.message + ' Refresh records before retrying an uncertain request.');
      } finally {
        lock.current = false;
        setBusy(false);
      }
    }
  };
}
