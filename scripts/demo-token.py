"""Issue a local-development JWT for an existing account; never use in production."""
import base64
import hashlib
import hmac
import json
import os
import sys
import time
import uuid

if len(sys.argv) not in (2, 3):
    raise SystemExit('Usage: python scripts/demo-token.py ACCOUNT_UUID [CUSTOMER|AGENT|ADMIN|SUPPORT]')
account = str(uuid.UUID(sys.argv[1]))
role = sys.argv[2].upper() if len(sys.argv) == 3 else 'CUSTOMER'
if role not in ('CUSTOMER', 'AGENT', 'ADMIN', 'SUPPORT'):
    raise SystemExit('Invalid role')
secret = os.environ.get('PAYLINK_SECURITY_JWT_SECRET', 'paylink-local-jwt-secret-at-least-32-bytes')


def encode(data):
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode()


header = encode(json.dumps({'alg': 'HS256', 'typ': 'JWT'}, separators=(',', ':')).encode())
payload = encode(json.dumps({'sub': account, 'roles': [role], 'exp': int(time.time()) + 3600},
                            separators=(',', ':')).encode())
message = f'{header}.{payload}'
signature = encode(hmac.new(secret.encode(), message.encode(), hashlib.sha256).digest())
print(f'{message}.{signature}')
