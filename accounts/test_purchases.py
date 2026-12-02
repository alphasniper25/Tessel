import concurrent.futures
import hashlib
import tempfile
import unittest
from pathlib import Path
from uuid import uuid4

from service import Accounts, Problem


class CurrencyPacks(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.wallet = str(uuid4())
        self.state, self.product, self.quantity = "PURCHASED", "tessel_coins_500", 1
        self.consumption = "CONSUMPTION_STATE_YET_TO_BE_CONSUMED"
        self.path = str(Path(folder.name) / "account.sqlite")
        self.service = Accounts(self.path, "aud", play_package="com.kreatonik.tessel.debug", play_lookup=self.lookup)

    def lookup(self, package, token):
        self.assertEqual(package, "com.kreatonik.tessel.debug")
        return {"obfuscatedExternalAccountId": hashlib.sha256(self.wallet.encode()).hexdigest(),
                "purchaseStateContext": {"purchaseState": self.state}, "productLineItem": [
                    {"productId": self.product, "productOfferDetails": {
                        "quantity": self.quantity, "consumptionState": self.consumption}}]}

    def claim(self, token="purchase", wallet=None):
        return self.service.process("purchase", {"wallet": wallet or self.wallet, "token": token})

    def test_concurrent_retry_grants_once_and_wallet_recovers(self):
        with concurrent.futures.ThreadPoolExecutor(4) as workers:
            for total in workers.map(lambda _: self.claim(), range(4)):
                self.assertEqual(total, {"coins": 500, "gems": 0})
        self.assertEqual(self.claim(None)["coins"], 500)
        self.product, self.quantity = "tessel_gems_8", 2
        self.assertEqual(self.claim("second"), {"coins": 500, "gems": 16})
        with self.assertRaises(Problem):
            self.claim(wallet=str(uuid4()))

    def test_pending_consumed_canceled_unknown_and_wrong_owner(self):
        for self.state in ("PENDING", "CANCELLED"):
            with self.assertRaises(Problem): self.claim()
        self.state = "PURCHASED"
        self.consumption = "CONSUMPTION_STATE_CONSUMED"
        with self.assertRaises(Problem): self.claim()
        self.consumption = "CONSUMPTION_STATE_YET_TO_BE_CONSUMED"
        with self.assertRaises(Problem): self.claim(wallet=str(uuid4()))
        self.product = "other"
        with self.assertRaises(Problem): self.claim()
        self.assertEqual(self.claim(None), {"coins": 0, "gems": 0})

    def test_unconfigured_store_cannot_authorize(self):
        self.service.play_package = ""
        with self.assertRaises(Problem) as e:
            self.claim(None)
        self.assertEqual(e.exception.status, 503)
