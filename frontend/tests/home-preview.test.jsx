import test from 'node:test';
import assert from 'node:assert/strict';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AuthProvider } from '../src/context/AuthContext';
import { HomePage } from '../src/pages/HomePage';

function publicHome() {
  globalThis.localStorage = { getItem: () => null };
  return renderToStaticMarkup(
    <MemoryRouter><AuthProvider><HomePage /></AuthProvider></MemoryRouter>
  );
}

test('public homepage includes the original dataset films and their real posters', () => {
  const html = publicHome();
  assert.match(html, /Star Wars: Episode IV - A New Hope/);
  assert.match(html, /Shutter Island/);
  assert.match(html, /m\.media-amazon\.com\/images/);
});

test('public preview still offers sign-in and keeps the demonstration series', () => {
  const html = publicHome();
  assert.match(html, /href="\/login"/);
  assert.match(html, /Caminos del mar/);
});
