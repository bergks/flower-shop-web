import { useEffect, useState } from 'react';

// Keep the result tied to the exact load that produced it.
export function useResource(load) {
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setResult({ load, revision, data });
      },
      (error) => {
        if (!controller.signal.aborted) setResult({ load, revision, error });
      },
    );
    return () => controller.abort();
  }, [load, revision]);

  const current = result?.load === load && result.revision === revision ? result : null;
  return {
    data: current?.data,
    error: current?.error,
    loading: !current,
    reload: () => setRevision((value) => value + 1),
  };
}
