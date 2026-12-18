"""Create a local customer and verify one successful payment per mock biller."""
import base64, hashlib, hmac, json, os, time, urllib.request, urllib.error, uuid

base = os.environ.get('PAYLINK_BASE_URL', 'http://localhost:8080').rstrip('/')
def request(path, data=None, token=None, key=None):
    headers = {'Content-Type': 'application/json'}
    if token: headers['Authorization'] = 'Bearer ' + token
    if key: headers['Idempotency-Key'] = key
    req = urllib.request.Request(base + path, data=None if data is None else json.dumps(data).encode(), headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=15) as response:
            content = response.read()
            return json.loads(content) if content else None
    except urllib.error.HTTPError as exc:
        raise RuntimeError(f'{path} {exc.code}: {exc.read().decode()}') from exc

account = request('/api/accounts', {'phone': '01' + str(uuid.uuid4().int)[:9], 'displayName': 'Demo', 'password': 'password123'})['accountId']
def enc(value): return base64.urlsafe_b64encode(value).rstrip(b'=').decode()
header = enc(b'{"alg":"HS256","typ":"JWT"}')
claims = enc(json.dumps({'sub': account, 'roles': ['CUSTOMER'], 'exp': int(time.time()) + 3600}).encode())
message = header + '.' + claims
secret = os.environ.get('PAYLINK_SECURITY_JWT_SECRET', 'paylink-local-jwt-secret-at-least-32-bytes').encode()
token = message + '.' + enc(hmac.new(secret, message.encode(), hashlib.sha256).digest())
request('/api/payments/wallet/card-topups', {'paymentToken': 'SIMULATED_APPROVED', 'amount': 2000}, token, str(uuid.uuid4()))
for provider in ('ELECTROCO', 'AQUACO', 'TOPUPNET'):
    body = {'billerCode': provider, 'serviceCode': provider + '_DEMO', 'customerInputs': {'accountNumber': '12345'}}
    quote = request('/api/payments/inquiries', body, token)
    payment = request('/api/payments', dict(body, quoteId=quote['quoteId']), token, str(uuid.uuid4()))
    for attempt in range(30):
        status = request('/api/payments/' + payment['paymentId'], token=token)
        if status['status'] in ('COMPLETED', 'REFUNDED', 'REJECTED'): break
        time.sleep(1)
    print(provider, status['status'])
    assert status['status'] == 'COMPLETED', status
