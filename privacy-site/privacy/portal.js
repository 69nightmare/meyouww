'use strict';
const backend = '__PUBLIC_URL__';
const publicKey = '__PUBLIC_KEY__';
const byId = (id) => document.getElementById(id);
let session;
let address;
async function post(path, body, token) {
  const headers = {'Content-Type': 'application/json', apikey: publicKey};
  if (token) headers.Authorization = 'Bearer ' + token;
  const response = await fetch(backend + path, {method: 'POST', headers, body: JSON.stringify(body), cache: 'no-store', credentials: 'omit'});
  if (!response.ok) throw new Error(String(response.status));
  return response.json();
}
function submit(formId, task, failure) {
  const form = byId(formId);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const button = form.querySelector('button');
    button.disabled = true;
    try { await task(); } catch { byId('status').textContent = failure; }
    finally { button.disabled = false; }
  });
}
submit('address', async () => {
  address = byId('email').value.trim();
  await post('/auth/v1/otp', {email: address, create_user: false});
  byId('address').hidden = true;
  byId('verify').hidden = false;
  byId('status').textContent = 'Check your email for the code.';
  byId('code').focus();
}, 'Unable to send a code. Check your connection and account email, then try again.');
submit('verify', async () => {
  const auth = await post('/auth/v1/verify', {email: address, token: byId('code').value.trim(), type: 'email'});
  if (!auth.access_token) throw new Error('Verification failed');
  session = auth.access_token;
  byId('code').value = '';
  byId('verify').hidden = true;
  byId('request').hidden = false;
  byId('status').textContent = 'Email verified.';
}, 'Verification failed. Check the code or reload this page to request a fresh one.');
submit('request', async () => {
  const receipt = await post('/rest/v1/rpc/submit_privacy_request', {p_kind: byId('kind').value, p_note: byId('note').value}, session);
  if (typeof receipt !== 'string' || !receipt) throw new Error('Missing receipt');
  byId('request').hidden = true;
  byId('note').value = '';
  byId('status').textContent = 'Request received. Save your receipt: ' + receipt;
  const current = session;
  session = undefined;
  await post('/auth/v1/logout?scope=local', {}, current).catch(() => {});
}, 'Request could not be submitted. Try again, or reload to verify your email again.');
