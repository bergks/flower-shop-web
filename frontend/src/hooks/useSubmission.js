import { useRef, useState } from 'react';

export function useSubmission() {
  const inFlight = useRef(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState(null);

  async function submit(action, onSuccess) {
    if (inFlight.current) return;
    inFlight.current = true;
    setPending(true);
    setError(null);
    try {
      onSuccess?.(await action());
    } catch (failure) {
      setError(failure);
    } finally {
      inFlight.current = false;
      setPending(false);
    }
  }

  return { pending, error, submit, clearError: () => setError(null) };
}
