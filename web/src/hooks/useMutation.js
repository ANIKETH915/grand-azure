import { useRef, useState } from "react";
import { useSession } from "../context/SessionContext.jsx";
export function useMutation() {
  const {
    call
  } = useSession();
  const lock = useRef(false);
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(''),
    [message, setMessage] = useState('');
  async function run(path, options, success) {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const data = await call(path, options);
      success?.(data);
      setMessage('Saved.');
      return data;
    } catch (e) {
      setError(e.message || 'Could not save this change. Please check the details and try again.');
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  return {
    run,
    clear: () => { setError(''); setMessage(''); },
    busy,
    error,
    message
  };
}
