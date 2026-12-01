import { fieldMessage, normalizeApiError } from '../api/errors.js';

export const maxCsvBytes = 5 * 1024 * 1024;
export const importModes = {
  CREATE_ONLY: 'Только новые заказы',
  UPSERT: 'Создание и обновление',
};

export function exportOrderParams({ page, size, ...filters }) {
  return filters;
}

export function csvFilename(disposition = '') {
  const encoded = /(?:^|;)\s*filename\*=UTF-8'[^']*'([^;]+)/i.exec(disposition)?.[1];
  const regular = /(?:^|;)\s*filename\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]+))/i.exec(disposition);
  let name = regular?.[1]?.replace(/\\(.)/g, '$1') ?? regular?.[2];
  if (encoded) {
    try { name = decodeURIComponent(encoded.trim()); } catch { /* use filename fallback */ }
  }
  const basename = name?.split(/[/\\]/).at(-1).replace(/[\x00-\x1f]/g, '').trim();
  return basename && basename !== '.' && basename !== '..' ? basename : 'orders.csv';
}

export function downloadCsv(data, filename) {
  const url = URL.createObjectURL(data);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export const initialImport = { file: null, mode: 'CREATE_ONLY', preview: null, applied: null };

export function changeImport(state, action) {
  switch (action.type) {
    case 'file': return { ...state, file: action.value, preview: null, applied: null };
    case 'mode': return { ...state, mode: action.value, preview: null, applied: null };
    case 'preview': return { ...state, preview: action.value, applied: null };
    case 'apply': return { ...state, applied: action.value };
    default: return state;
  }
}

export function canApplyImport({ preview, applied }) {
  return Boolean(preview && preview.created + preview.updated > 0 && !applied);
}

const rowErrors = {
  DUPLICATE_ORDER_NUMBER: 'Номер заказа повторяется в файле.',
  ORDER_ALREADY_EXISTS: 'Заказ с таким номером уже существует.',
  INVALID_COLUMN_COUNT: 'Число столбцов отличается от заголовка.',
  REQUIRED_FIELD: 'Заполните поле.',
  INVALID_VALUE: 'Проверьте значение.',
  INTERNAL_ERROR: 'Сервер не смог обработать заказ.',
};

export function csvRowError({ code, message }) {
  if (Object.hasOwn(rowErrors, code)) return rowErrors[code];
  if (code === 'VALIDATION_FAILED') return fieldMessage(message);
  return normalizeApiError({ response: { status: 400, data: { code, message } } }).message;
}
