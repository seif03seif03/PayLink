"""HTTP-level tests for the local biller simulations."""
import json
import os
import threading
import unittest
import urllib.request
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


if __name__ == '__main__':
    unittest.main()
