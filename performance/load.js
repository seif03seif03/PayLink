import http from 'k6/http';
import crypto from 'k6/crypto';
import encoding from 'k6/encoding';
import execution from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';

const rate = Number(__ENV.RATE || 100);
const warmup = Number(__ENV.WARMUP_SECONDS || 30);
const steady = Number(__ENV.MEASURE_SECONDS || 60);
const offset = Number(__ENV.BASE_OFFSET || 0);
const key = 'performance-only-secret-at-least-32-bytes';
const held = new Counter('payment_held');
const errors = new Counter('payment_errors');
const serverDuration = new Trend('paylink_server_ms', true);
const marker = new Counter('measurement_marker');
export const options = {
  scenarios: {
    warmup: { executor:'constant-arrival-rate', rate, timeUnit:'1s', duration:`${warmup}s`,
      preAllocatedVUs:200, maxVUs:300, gracefulStop:'30s' },
    measured: { executor:'constant-arrival-rate', rate, timeUnit:'1s', startTime:`${warmup}s`, duration:`${steady}s`,
      preAllocatedVUs:200, maxVUs:300, gracefulStop:'30s' }
  },
  thresholds: { 'payment_errors{scenario:measured}':['count==0'],
    'dropped_iterations{scenario:measured}':['count==0'],
    'paylink_server_ms{scenario:measured}':['p(95)<300'] }
};
function id(prefix,n) {
  const x=crypto.md5(`${prefix}-${n}`,'hex');
  return `${x.slice(0,8)}-${x.slice(8,12)}-${x.slice(12,16)}-${x.slice(16,20)}-${x.slice(20)}`;
}
function token(account) {
  const header=encoding.b64encode(JSON.stringify({alg:'HS256',typ:'JWT'}),'rawurl');
  const payload=encoding.b64encode(JSON.stringify({sub:account,roles:['CUSTOMER'],exp:Math.floor(Date.now()/1000)+3600}),'rawurl');
  const data=`${header}.${payload}`;
  return `${data}.${crypto.hmac('sha256',key,data,'base64rawurl')}`;
}
export default function () {
  const measured=execution.scenario.name === 'measured';
  const n=offset + (measured ? 4001 : 1) + execution.scenario.iterationInTest;
  if (measured && execution.scenario.iterationInTest === 0) marker.add(1);
  const response=http.post('http://app:8080/api/payments',JSON.stringify({quoteId:id('quote',n),
    billerCode:'ELECTROCO',serviceCode:'POWER',customerInputs:{meter:'123'}}),{
    headers:{'Content-Type':'application/json','Authorization':`Bearer ${token(id('acct',n))}`,
      'Idempotency-Key':`load-${n}`},timeout:'30s',tags:{name:'payment_create'}
  });
  let status='';
  try { status=response.json('status'); } catch (_) { /* error is counted below */ }
  const timing=response.headers['Server-Timing'] || '';
  const match=timing.match(/paylink;dur=([0-9.]+)/);
  if (match) serverDuration.add(Number(match[1]));
  if (response.status === 201 && status === 'FUNDS_HELD' && match) held.add(1);
  else { errors.add(1); if (execution.scenario.iterationInTest < 3) console.error(`status=${response.status} body=${response.body} timing=${timing}`); }
}
