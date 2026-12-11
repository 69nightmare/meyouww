const {readFileSync} = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const elements = new Map();
function element(id) {
  if (!elements.has(id)) elements.set(id, {
    value: '', button: {}, addEventListener(_, handler) { this.submit = handler; },
    querySelector() { return this.button; }, focus() {},
  });
  return elements.get(id);
}
async function main() {
  const calls = [];
  const replies = [];
  const fetch = async (address, options) => {
    calls.push({ address, ...options, body: JSON.parse(options.body) });
    const reply = replies.shift();
    return { ok: reply !== false, json: async () => reply };
  };
  const script = readFileSync(process.argv[2], 'utf8');
  assert.ok(!script.includes('__PUBLIC_'));
  vm.runInNewContext(script, { document: { getElementById: element }, fetch });
  async function submit(id, ...responses) {
    replies.push(...responses);
    await element(id).submit({ preventDefault() {} });
    assert.equal(element(id).button.disabled, false);
  }
  element('email').value = 'example@example.invalid';
  await submit('address', {});
  assert.deepEqual(calls[0].body, { email: element('email').value, create_user: false });
  element('code').value = '123456';
  await submit('verify', false);
  assert.match(element('status').textContent, /Verification failed/);
  await submit('verify', { access_token: 'synthetic-session' });
  assert.equal(element('code').value, '');
  element('kind').value = 'deletion';
  await submit('request', false);
  assert.match(element('status').textContent, /could not be submitted/);
  await submit('request', 'synthetic-receipt', {});
  assert.equal(calls.at(-2).headers.Authorization, 'Bearer synthetic-session');
  assert.match(calls.at(-1).address, /logout\?scope=local$/);
  assert.match(element('status').textContent, /synthetic-receipt/);
  console.log('Privacy request form passed verification, retry, and receipt tests.');
}
main().catch(error => { console.error(error); process.exitCode = 1; });
