import { useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import * as monaco from 'monaco-editor/editor/editor.api';
import 'monaco-editor/languages/definitions/java/register';
import EditorWorker from 'monaco-editor/editor/editor.worker?worker';
import './style.css';

self.MonacoEnvironment = { getWorker: () => new EditorWorker() };

async function api(path, method = 'GET', body) {
  const res = await fetch('/api/problems' + path, {
    method,
    headers: body ? { 'Content-Type': 'application/json' } : {},
    body: body ? JSON.stringify(body) : undefined,
  });
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.message || `Request failed (${res.status})`);
  return data;
}

// Nothing on the site can be copied to the computer's clipboard.
document.addEventListener('copy', (e) => { e.preventDefault(); e.clipboardData?.setData('text/plain', ''); });
document.addEventListener('cut', (e) => { e.preventDefault(); e.clipboardData?.setData('text/plain', ''); });

function App() {
  const [hash, setHash] = useState(location.hash);
  useEffect(() => {
    const on = () => setHash(location.hash);
    addEventListener('hashchange', on);
    return () => removeEventListener('hashchange', on);
  }, []);
  const name = hash.replace(/^#\/?/, '');
  return name ? <Problem key={name} name={name} /> : <List />;
}

function List() {
  const [list, setList] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => { api('').then(setList).catch((e) => setError(e.message)); }, []);
  return (
    <div className="list">
      <h1>2232Lab</h1>
      {error && <pre className="error">{error}</pre>}
      {list?.length === 0 && <p>No problems yet. Add a folder to problems/.</p>}
      {list?.map((p) => (
        <a key={p.name} href={'#/' + p.name}>
          <span className="check">{p.solved ? '\u2713' : ''}</span> {p.title} <small>{p.name}</small>
        </a>
      ))}
    </div>
  );
}

const FILE_NAME = /^[A-Za-z_$][A-Za-z0-9_$]*\.java$/;
let clip = '';   // what was copied inside the editor (never the real clipboard)

function Problem({ name }) {
  const [p, setP] = useState(null);
  const [tabs, setTabs] = useState([]);
  const [active, setActive] = useState('');
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState('');
  const [saved, setSaved] = useState('');
  const [notice, setNotice] = useState('');
  const box = useRef();
  const editor = useRef();
  const models = useRef({});
  const timer = useRef();

  const files = () => Object.fromEntries(Object.entries(models.current).map(([f, m]) => [f, m.getValue()]));

  async function save() {
    clearTimeout(timer.current);
    try { await api(`/${name}/files`, 'PUT', { files: files() }); setSaved('Saved'); }
    catch (e) { setSaved('Not saved: ' + e.message); }
  }
  function saveSoon() { setSaved('Saving...'); clearTimeout(timer.current); timer.current = setTimeout(save, 800); }

  function addModel(file, code) {
    const m = monaco.editor.createModel(code, 'java');
    m.onDidChangeContent(saveSoon);
    models.current[file] = m;
  }
  function load(fileMap) {
    Object.values(models.current).forEach((m) => m.dispose());
    models.current = {};
    Object.entries(fileMap).forEach(([f, code]) => addModel(f, code));
    const names = Object.keys(fileMap);
    setTabs(names);
    show(names[0]);
  }
  function show(file) {
    setActive(file);
    editor.current?.setModel(models.current[file]);
  }

  useEffect(() => {
    editor.current = monaco.editor.create(box.current, {
      theme: 'vs-dark', fontSize: 14, minimap: { enabled: false }, automaticLayout: true,
      contextmenu: false, dragAndDrop: false, dropIntoEditor: { enabled: false }, editContext: false,
    });
    lockClipboard(editor.current, (msg) => { setNotice(msg); setTimeout(() => setNotice(''), 3500); });
    api('/' + name).then((d) => { setP(d); load(d.files); }).catch((e) => setP({ error: e.message, title: name }));
    return () => { clearTimeout(timer.current); Object.values(models.current).forEach((m) => m.dispose()); editor.current.dispose(); };
  }, [name]);

  async function judge(kind) {
    setBusy(kind); setResult(null);
    try { setResult(await api(`/${name}/${kind}`, 'POST', { files: files() })); setSaved('Saved'); clearTimeout(timer.current); }
    catch (e) { setResult({ status: 'Error', message: e.message, cases: [] }); }
    finally { setBusy(''); }
  }

  function addFile() {
    const f = prompt('New file name (for example MyStack.java):');
    if (!f) return;
    if (!FILE_NAME.test(f) || models.current[f]) { alert('Use a new name like MyStack.java'); return; }
    addModel(f, `public class ${f.replace('.java', '')} {\n\n}\n`);
    setTabs(Object.keys(models.current)); show(f); save();
  }
  function renameFile(f) {
    const n = prompt('Rename file:', f);
    if (!n || n === f) return;
    if (!FILE_NAME.test(n) || models.current[n]) { alert('Use a new name like MyStack.java'); return; }
    const code = models.current[f].getValue();
    models.current[f].dispose(); delete models.current[f];
    addModel(n, code);
    setTabs(Object.keys(models.current)); show(n); save();
  }
  function deleteFile(f) {
    if (!confirm(`Delete ${f}?`)) return;
    models.current[f].dispose(); delete models.current[f];
    const rest = Object.keys(models.current);
    setTabs(rest); show(rest[0]); save();
  }
  function reset() {
    if (confirm('Throw away your code and start over from the starter code?')) { load(p.starter); save(); }
  }

  const ready = p && !p.error;
  return (
    <div className="page">
      <header>
        <a href="#/">&larr; Problems</a>
        <b>{p?.title}</b>
        <span className="saved">{saved}</span>
      </header>
      <main>
        <section className="left" onContextMenu={(e) => e.preventDefault()}>
          {p?.error && <pre className="error">{p.error}</pre>}
          {p?.interfaces && <p className="must">You must use interfaces.</p>}
          <pre className="text">{p?.instructions}</pre>
          {p?.samples?.map((s, i) => (
            <div key={i} className="sample">
              <b>Example {i + 1}</b>
              <div>Input</div><pre>{s.input || ' '}</pre>
              <div>Output</div><pre>{s.output || ' '}</pre>
            </div>
          ))}
        </section>
        <section className="right">
          <div className="tabs">
            {tabs.map((f) => (
              <span key={f} className={f === active ? 'tab on' : 'tab'} onClick={() => show(f)}
                    onDoubleClick={() => renameFile(f)} title="Double-click to rename">
                {f}{tabs.length > 1 && <i onClick={(e) => { e.stopPropagation(); deleteFile(f); }}>&times;</i>}
              </span>
            ))}
            <button onClick={addFile} title="Add a file">+</button>
            <button onClick={reset} className="reset">Reset</button>
          </div>
          <div className="editor" ref={box} />
          <div className="bar">
            <span className="notice">{notice}</span>
            <button disabled={!ready || busy} onClick={() => judge('run')}>{busy === 'run' ? 'Running...' : 'Run examples'}</button>
            <button disabled={!ready || busy} onClick={() => judge('submit')} className="submit">
              {busy === 'submit' ? 'Submitting...' : 'Submit'}
            </button>
          </div>
          <Result r={result} />
        </section>
      </main>
    </div>
  );
}

function Result({ r }) {
  if (!r) return <div className="result muted">Run checks the examples. Submit runs every test.</div>;
  const ok = r.status === 'Accepted';
  return (
    <div className="result">
      <h3 className={ok ? 'pass' : 'fail'}>{r.status}{r.total ? ` \u2014 ${r.passed} of ${r.total} tests passed` : ''}</h3>
      {r.message && <pre className="error">{r.message}</pre>}
      {r.cases?.map((c, i) => (
        <div key={i} className="case">
          <b className={c.pass ? 'pass' : 'fail'}>{c.pass ? '\u2713' : '\u2717'} Test {i + 1}</b>
          <div>Input</div><pre>{cut(c.input)}</pre>
          <div>Expected</div><pre>{cut(c.expected)}</pre>
          <div>Your output</div><pre>{cut(c.actual)}</pre>
        </div>
      ))}
    </div>
  );
}

const cut = (s) => (!s ? ' ' : s.length > 800 ? s.slice(0, 800) + '\n...' : s);

// Copy and paste work only inside the editor. What you copy there stays in the page, and
// text copied from anywhere else can't be pasted in. (A deterrent: Problem.java is in the repo.)
function lockClipboard(ed, warn) {
  const node = ed.getDomNode();
  const selected = () => {
    const sel = ed.getSelection(), m = ed.getModel();
    if (!sel || !m) return null;
    if (sel.isEmpty()) {
      const n = sel.startLineNumber;
      return { text: m.getLineContent(n) + '\n', range: new monaco.Range(n, 1, n + 1, 1) };
    }
    return { text: m.getValueInRange(sel), range: sel };
  };
  const copy = (cutting) => {
    const s = selected();
    if (!s) return;
    clip = s.text;
    if (cutting) ed.executeEdits('cut', [{ range: s.range, text: '' }]);
  };
  const paste = () => {
    if (!clip) { warn('Paste only works for code copied inside the editor. Type your code.'); return; }
    ed.executeEdits('paste', ed.getSelections().map((r) => ({ range: r, text: clip, forceMoveMarkers: true })));
  };
  // The keys: Monaco would otherwise use the real clipboard.
  const { KeyMod, KeyCode } = monaco;
  ed.addCommand(KeyMod.CtrlCmd | KeyCode.KeyC, () => copy(false));
  ed.addCommand(KeyMod.CtrlCmd | KeyCode.KeyX, () => copy(true));
  ed.addCommand(KeyMod.CtrlCmd | KeyCode.KeyV, paste);
  ed.addCommand(KeyMod.Shift | KeyCode.Insert, paste);
  // The browser's Edit menu and anything else that fires clipboard events.
  const block = (fn) => (e) => { e.preventDefault(); e.stopPropagation(); e.clipboardData?.setData('text/plain', ''); fn(); };
  node.addEventListener('copy', block(() => copy(false)), true);
  node.addEventListener('cut', block(() => copy(true)), true);
  node.addEventListener('paste', block(paste), true);
}

createRoot(document.getElementById('root')).render(<App />);
