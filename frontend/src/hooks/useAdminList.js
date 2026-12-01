import { useCallback, useEffect, useMemo } from 'react';
import { useSearchParams } from 'react-router';
import { useResource } from './useResource.js';

export function useAdminList(parse, fetchPage) {
  const [params, setParams] = useSearchParams();
  const query = useMemo(() => parse(params), [parse, params]);
  const load = useCallback((signal) => fetchPage(query, signal), [fetchPage, query]);
  const resource = useResource(load);
  const { data } = resource;
  const lastPage = data && Math.max(0, data.totalPages - 1);
  const changePage = useCallback((page, replace = false) => {
    const next = new URLSearchParams(params);
    if (page === 0) next.delete('page');
    else next.set('page', page);
    setParams(next, { replace });
  }, [params, setParams]);

  useEffect(() => {
    if (data && data.page > lastPage) changePage(lastPage, true);
  }, [data, lastPage, changePage]);

  const { page, ...filters } = query;
  return {
    query, resource, result: data && data.page <= lastPage ? data : null,
    filterKey: JSON.stringify(filters), setFilters: setParams, changePage,
  };
}
