import { useCallback, useState } from 'react';
import { deleteNote, listNotes, saveNote } from '../api/orders.js';
import { useResource } from '../hooks/useResource.js';
import { useSubmission } from '../hooks/useSubmission.js';
import { formatDateTime } from '../utils/format.js';
import { canEditNote, orderActions } from '../utils/orders.js';
import { Feedback } from './Feedback.jsx';
import { FormField } from './FormField.jsx';
import { FormActions, LoadState, Modal } from './WorkControls.jsx';

function NoteDialog({ orderId, mode, note, onClose, onDone }) {
  const { pending, error, submit } = useSubmission();
  const [content, setContent] = useState(note?.content ?? '');
  const [pinned, setPinned] = useState(note?.pinned ?? false);
  const remove = mode === 'delete';
  const title = remove ? 'Удалить заметку' : note ? 'Редактировать заметку' : 'Новая заметка';

  return <Modal title={title} onClose={onClose} pending={pending}>
    <form className="work-stack" onSubmit={(event) => {
      event.preventDefault();
      submit(
        () => remove ? deleteNote(orderId, note.id) : saveNote(orderId, note?.id, { content, pinned }),
        onDone,
      );
    }}>
      <Feedback error={error} />
      {remove ? <p>Удалить заметку без возможности восстановления?</p> : <>
        <FormField as="textarea" label="Заметка" rows={5} value={content} required disabled={pending}
          onChange={(event) => setContent(event.target.value)} error={error?.fieldErrors?.content} />
        <label className="work-check"><input type="checkbox" checked={pinned} disabled={pending}
          onChange={(event) => setPinned(event.target.checked)} /> Закреплена</label>
      </>}
      <FormActions onCancel={onClose} pending={pending} label={remove ? 'Удалить заметку' : 'Сохранить заметку'}
        disabled={!remove && !content.trim()} />
    </form>
  </Modal>;
}

export function OrderNotes({ order, user }) {
  const load = useCallback((signal) => listNotes(order.id, signal), [order.id]);
  const notes = useResource(load);
  const [dialog, setDialog] = useState(null);
  const { pending, error, submit } = useSubmission();
  const writable = orderActions(user, order).notes;

  return <section className="work-panel card work-stack" aria-labelledby="order-notes">
    <div className="work-header">
      <h2 id="order-notes">Заметки</h2>
      {writable && <button type="button" className="button button--secondary" disabled={pending}
        onClick={() => setDialog({ mode: 'create' })}>Добавить заметку</button>}
    </div>
    <LoadState resource={notes} loadingText="Загрузка заметок…" />
    <Feedback error={error} message={pending ? 'Обновление заметки…' : undefined} />
    {notes.data?.length === 0 && <p className="muted">Заметок пока нет.</p>}
    {notes.data?.map((note) => {
      const editable = canEditNote(user, order, note);
      return <article className="order-note" key={note.id}>
        <div className="work-actions">
          {note.pinned && <span className="badge">Закреплена</span>}
          <span className="muted">Автор {note.authorName || (note.authorId === user.id ? user.fullName : note.authorId)}</span>
        </div>
        <p className="work-text">{note.content}</p>
        <small className="muted">Создана {formatDateTime(note.createdAt)} · Изменена {formatDateTime(note.updatedAt)}</small>
        {editable && <div className="work-actions">
          <button type="button" className="text-button" disabled={pending}
            onClick={() => setDialog({ mode: 'edit', note })}>Редактировать</button>
          <button type="button" className="text-button" disabled={pending} onClick={() => {
            submit(() => saveNote(order.id, note.id, { content: note.content, pinned: !note.pinned }), notes.reload);
          }}>{note.pinned ? 'Открепить' : 'Закрепить'}</button>
          <button type="button" className="text-button" disabled={pending}
            onClick={() => setDialog({ mode: 'delete', note })}>Удалить</button>
        </div>}
      </article>;
    })}
    {writable && dialog && <NoteDialog orderId={order.id} {...dialog} onClose={() => setDialog(null)} onDone={() => {
      setDialog(null);
      notes.reload();
    }} />}
  </section>;
}
