import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

const baseUrl = process.argv[2] ?? 'http://127.0.0.1:8080';
const username = 'ci_' + randomBytes(8).toString('hex');
const password = randomBytes(18).toString('hex');
let session;

async function request(path, { method = 'GET', body, csrf } = {}) {
    const headers = {};
    if (session) headers.Cookie = session;
    if (csrf) headers['X-CSRF-TOKEN'] = csrf;
    if (body && !(body instanceof URLSearchParams)) {
        headers['Content-Type'] = 'application/json';
        body = JSON.stringify(body);
    }

    const response = await fetch(new URL(path, baseUrl), {
        method, body, headers, redirect: 'manual', signal: AbortSignal.timeout(5_000)
    });
    const cookie = response.headers.getSetCookie().find(value => value.startsWith('JSESSIONID='));
    if (cookie) session = cookie.split(';', 1)[0];
    return response;
}

async function waitForApplication() {
    for (let attempt = 0; attempt < 30; attempt++) {
        try {
            const response = await request('/login');
            await response.body?.cancel();
            if (response.status === 200) return;
        } catch {
            // Docker can expose the port before Spring is ready to accept requests.
        }
        await sleep(1_000);
    }
    throw new Error('HealthDiary did not become ready');
}

async function submitAccountForm(path) {
    const page = await request(path);
    assert.equal(page.status, 200, 'Could not open ' + path);
    const csrf = (await page.text()).match(/name="_csrf"\s+value="([^"]+)"/)?.[1];
    assert.ok(csrf, 'Missing form CSRF token for ' + path);
    return request(path, {
        method: 'POST',
        body: new URLSearchParams({ username, password, _csrf: csrf })
    });
}

await waitForApplication();
const registration = await submitAccountForm('/register');
assert.equal(registration.status, 302, 'Registration did not redirect');
assert.match(registration.headers.get('location') ?? '', /\/login\?registered$/);
const login = await submitAccountForm('/login');
assert.equal(login.status, 302, 'Login did not redirect');
assert.equal(new URL(login.headers.get('location'), baseUrl).pathname, '/');

const home = await request('/');
assert.equal(home.status, 200, 'Login did not establish an authenticated session');
const csrf = (await home.text()).match(/name="csrf"\s+content="([^"]+)"/)?.[1];
assert.ok(csrf, 'Missing authenticated CSRF token');

const date = '2026-01-15';
const measurement = { time: date + 'T09:00:00', metric: 'PULSE', value: 72, context: 'CI smoke test' };
const saved = await request('/api/measurements', { method: 'POST', body: measurement, csrf });
assert.equal(saved.status, 200, 'Could not save a measurement in PostgreSQL');

const report = await request('/api/report?from=' + date + '&to=' + date);
assert.equal(report.status, 200, 'Could not read the report');
const { measurements } = await report.json();
assert.equal(measurements.length, 1);
assert.equal(measurements[0].data.metric, measurement.metric);
assert.equal(measurements[0].data.value, measurement.value);
assert.equal(measurements[0].data.context, measurement.context);
console.log('Registration, login, PostgreSQL write and report API passed');
