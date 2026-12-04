import hashlib
import unittest
from subscriptions import verify


class SubscriptionTests(unittest.TestCase):
    def setUp(self):
        self.wallet = "cb500000-0000-0000-0000-000000000001"
        self.order = {"externalAccountIdentifiers": {"obfuscatedExternalAccountId": hashlib.sha256(self.wallet.encode()).hexdigest()},
                      "acknowledgementState": "ACKNOWLEDGEMENT_STATE_PENDING", "subscriptionState": "SUBSCRIPTION_STATE_ACTIVE",
                      "lineItems": [{"productId": "tessel_premium", "offerDetails": {"basePlanId": "monthly"},
                                     "expiryTime": "2027-01-02T00:00:00Z"}]}
        self.ack = []

    def claim(self, now=0):
        return verify({"wallet": self.wallet, "token": "test"}, "test.app", True, now,
                      ValueError, lambda *_: self.order, lambda *args: self.ack.append(args))["seconds"]

    def test_active_grace_and_canceled_paid_period(self):
        for state in ("ACTIVE", "IN_GRACE_PERIOD", "CANCELED"):
            self.order["subscriptionState"] = "SUBSCRIPTION_STATE_" + state
            self.assertEqual(self.claim(), 3600)
        self.assertEqual(len(self.ack), 3)
        self.order["acknowledgementState"] = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"
        self.assertEqual(self.claim(), 3600)
        self.assertEqual(len(self.ack), 3)

    def test_expired_on_hold_and_wrong_plan_get_no_benefits(self):
        self.assertEqual(self.claim(2_000_000_000), 0)
        for state in ("PENDING", "ON_HOLD", "EXPIRED", "PAUSED"):
            self.order["subscriptionState"] = "SUBSCRIPTION_STATE_" + state
            self.assertEqual(self.claim(), 0)
        self.order["subscriptionState"] = "SUBSCRIPTION_STATE_ACTIVE"
        self.order["lineItems"][0]["offerDetails"]["basePlanId"] = "different"
        self.assertEqual(self.claim(), 0)
        self.assertEqual(self.ack, [])

    def test_wrong_wallet_rejected_and_missing_receipt_never_grants(self):
        self.order["externalAccountIdentifiers"] = {}
        with self.assertRaises(ValueError):
            self.claim()
        self.order = {}
        self.assertEqual(self.claim(), 0)
