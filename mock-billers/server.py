"""Development-only billers. Each container serves one provider's protocol."""
import hashlib
import hmac
import json
import os
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from xml.sax.saxutils import escape

PROVIDER = os.environ['PROVIDER']
TOKEN = os.environ.get('MOCK_TOKEN', 'paylink-local-token')
SECRET = os.environ.get('MOCK_SIGNING_SECRET', 'paylink-local-signing-secret')
payments = {}


def payment_outcome(inputs):
    if inputs.get('accountNumber') == 'REFUSE':
        return 'REFUSED', 'Mock biller refused payment'
    return 'SUCCESS', 'approved'


def xml_inputs(root):
    return {element.get('name'): element.text or '' for element in root.findall('./Inputs/Input')}


def v2_response(result):
    names = {'paymentReference': 'payment_reference', 'billerReference': 'biller_reference',
             'customerName': 'customer_name', 'amount': 'amount_piasters', 'eventId': 'event_id'}
    return {names.get(key, key): value for key, value in result.items()}


class Handler(BaseHTTPRequestHandler):
    def request_body(self):
        if self.headers.get('Transfer-Encoding', '').lower() != 'chunked':
            return self.rfile.read(int(self.headers.get('Content-Length', '0')))
        chunks = []
        while True:
            size = int(self.rfile.readline().split(b';', 1)[0].strip(), 16)
            if not size:
                while self.rfile.readline().strip():
                    pass
                return b''.join(chunks)
            chunks.append(self.rfile.read(size))
            if self.rfile.read(2) != b'\r\n':
                raise ValueError('invalid chunk')

    def respond(self, status, body, content_type='application/json'):
        data = (json.dumps(body) if isinstance(body, dict) else body).encode()
        self.send_response(status)
        self.send_header('Content-Type', content_type)
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == '/health':
            return self.respond(200, {'status': 'UP', 'provider': PROVIDER})
        if self.headers.get('Authorization') != 'Bearer ' + TOKEN:
            return self.respond(401, {'error': 'unauthorized'})
        reference = self.path.rsplit('/', 1)[-1]
        version_two = PROVIDER == 'electroco' and self.path.startswith('/v2/payments/')
        if version_two:
            signature = hmac.new(SECRET.encode(), f'STATUS\n{reference}'.encode(), hashlib.sha256).hexdigest()
            if not hmac.compare_digest(signature, self.headers.get('X-PayLink-Signature', '')):
                return self.respond(401, {'error': 'invalid signature'})
        result = payments.get(reference, {'status': 'UNKNOWN'})
        return self.respond(200, v2_response(result) if version_two else result)

    def do_POST(self):
        if self.headers.get('Authorization') != 'Bearer ' + TOKEN:
            return self.respond(401, {'error': 'unauthorized'})
        try:
            raw = self.request_body()
            if PROVIDER == 'aquaco' and self.path == '/soap':
                return self.soap(raw)
            body = json.loads(raw)
            prefix = '/v2' if self.path.startswith('/v2/') else '/v1' if PROVIDER == 'electroco' else ''
            if self.path not in (prefix + '/inquiries', prefix + '/payments'):
                return self.respond(404, {'error': 'not found'})
            inquiry = self.path.endswith('/inquiries')
            if PROVIDER == 'electroco' and prefix == '/v2':
                inputs = '&'.join(f'{k}={v}' for k, v in sorted(body['customer_inputs'].items()))
                canonical = (f"INQUIRY\n{body['service_code']}\n{inputs}" if inquiry else
                             f"{body['payment_reference']}\n{body['biller_reference']}\n{body['amount_piasters']}\n{inputs}")
                signature = hmac.new(SECRET.encode(), canonical.encode(), hashlib.sha256).hexdigest()
                if not hmac.compare_digest(signature, self.headers.get('X-PayLink-Signature', '')):
                    return self.respond(401, {'error': 'invalid signature'})
            if inquiry:
                result = {'status': 'SUCCESS', 'billerReference': 'MOCK-BILL-001',
                          'customerName': 'Demo Customer', 'amount': 35000 if prefix == '/v2' else 350,
                          'currency': 'EGP', 'message': 'approved'}
                return self.respond(200, v2_response(result) if prefix == '/v2' else result)
            version_two = PROVIDER == 'electroco' and prefix == '/v2'
            reference = body['payment_reference'] if version_two else body['paymentReference']
            inputs = body['customer_inputs'] if version_two else body.get('customerInputs', {})
            biller_reference = body['biller_reference'] if version_two else body['billerReference']
            status, message = payment_outcome(inputs)
            result = {'status': status, 'paymentReference': reference,
                      'billerReference': biller_reference, 'message': message}
            payments[reference] = result
            return self.respond(200, v2_response(result) if version_two else result)
        except (KeyError, ValueError, TypeError, ET.ParseError):
            return self.respond(400, {'error': 'invalid request'})

    def soap(self, raw):
        root = ET.fromstring(raw)
        if root.tag == 'Inquiry':
            xml = ('<Response><Status>SUCCESS</Status><BillerReference>MOCK-BILL-001</BillerReference>'
                   '<CustomerName>Demo Customer</CustomerName><Amount>350.00</Amount>'
                   '<Message>approved</Message></Response>')
        elif root.tag in ('Payment', 'StatusQuery'):
            reference = root.findtext('PaymentReference')
            if not reference:
                raise ValueError('missing reference')
            previous = payments.get(reference, {})
            biller_reference = root.findtext('BillerReference') or previous.get('billerReference', 'MOCK-BILL-001')
            status = previous.get('status', 'UNKNOWN')
            message = 'approved'
            if root.tag == 'Payment':
                status, message = payment_outcome(xml_inputs(root))
                payments[reference] = {'status': status, 'billerReference': biller_reference}
            xml = (f'<Response><Status>{status}</Status><BillerReference>{escape(biller_reference)}</BillerReference>'
                   f'<Message>{escape(message)}</Message></Response>')
        else:
            return self.respond(404, {'error': 'not found'})
        return self.respond(200, xml, 'text/xml')


if __name__ == '__main__':
    ThreadingHTTPServer(('0.0.0.0', 8080), Handler).serve_forever()
