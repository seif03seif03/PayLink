"""HTTP-level tests for the local biller simulations."""
import json
import hashlib
import hmac
import os
import threading
import unittest
import urllib.request
import xml.etree.ElementTree as ET
from http.server import ThreadingHTTPServer

os.environ.setdefault('PROVIDER', 'electroco')
import server


class MockBillerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.http = ThreadingHTTPServer(('127.0.0.1', 0), server.Handler)
        cls.thread = threading.Thread(target=cls.http.serve_forever, daemon=True)
        cls.thread.start()
        cls.url = f'http://127.0.0.1:{cls.http.server_port}'

    @classmethod
    def tearDownClass(cls):
        cls.http.shutdown()
        cls.http.server_close()
        cls.thread.join()

    def test_refused_electroco_payment(self):
        body = {'paymentReference': 'reject-1', 'billerReference': 'bill-1', 'amount': 350,
                'customerInputs': {'accountNumber': 'REFUSE'}}
        request = urllib.request.Request(self.url + '/v1/payments', data=json.dumps(body).encode(),
                                         headers={'Authorization': 'Bearer ' + server.TOKEN,
                                                  'Content-Type': 'application/json'})
        with urllib.request.urlopen(request) as response:
            result = json.load(response)
        self.assertEqual('REFUSED', result['status'])
        self.assertIn('refus', result['message'].lower())

    def test_electroco_v2_rejects_missing_status_signature(self):
        request = urllib.request.Request(self.url + '/v2/payments/unknown',
                                         headers={'Authorization': 'Bearer ' + server.TOKEN})
        with self.assertRaises(urllib.error.HTTPError) as failure:
            urllib.request.urlopen(request)
        self.assertEqual(401, failure.exception.code)
        failure.exception.close()
        signature = hmac.new(server.SECRET.encode(), b'STATUS\nunknown', hashlib.sha256).hexdigest()
        request.add_header('X-PayLink-Signature', signature)
        with urllib.request.urlopen(request) as response:
            self.assertEqual('UNKNOWN', json.load(response)['status'])

    def test_aquaco_payment_can_be_refused(self):
        server.PROVIDER = 'aquaco'
        self.addCleanup(setattr, server, 'PROVIDER', 'electroco')
        body = (b'<Payment><PaymentReference>aqua-reject</PaymentReference>'
                b'<BillerReference>bill-2</BillerReference><Amount>350</Amount>'
                b'<Inputs><Input name="accountNumber">REFUSE</Input></Inputs></Payment>')
        request = urllib.request.Request(self.url + '/soap', data=body,
                                         headers={'Authorization': 'Bearer ' + server.TOKEN,
                                                  'Content-Type': 'text/xml'})
        with urllib.request.urlopen(request) as response:
            root = ET.fromstring(response.read())
        self.assertEqual('REFUSED', root.findtext('Status'))
        self.assertIn('refus', root.findtext('Message').lower())

    def test_aquaco_status_query_preserves_recorded_biller_reference(self):
        server.PROVIDER = 'aquaco'
        self.addCleanup(setattr, server, 'PROVIDER', 'electroco')
        headers = {'Authorization': 'Bearer ' + server.TOKEN, 'Content-Type': 'text/xml'}
        payment = (b'<Payment><PaymentReference>aqua-status</PaymentReference>'
                   b'<BillerReference>actual-reference</BillerReference><Amount>350</Amount>'
                   b'<Inputs/></Payment>')
        query = b'<StatusQuery><PaymentReference>aqua-status</PaymentReference></StatusQuery>'
        for body in (payment, query):
            request = urllib.request.Request(self.url + '/soap', data=body, headers=headers)
            with urllib.request.urlopen(request) as response:
                root = ET.fromstring(response.read())
        self.assertEqual('SUCCESS', root.findtext('Status'))
        self.assertEqual('actual-reference', root.findtext('BillerReference'))


if __name__ == '__main__':
    unittest.main()
