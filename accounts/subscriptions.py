"""Verify the monthly base plan with Google Play before issuing a short benefit lease."""
import hashlib
import re
from datetime import datetime
from urllib.parse import quote

PRODUCT = "tessel_premium"
PLAN = "monthly"
LEASE_SECONDS = 3600


def lookup(package, token):
    import google.auth
    from google.auth.transport.requests import AuthorizedSession
    credentials, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/androidpublisher"])
    base = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" + quote(package, safe="")
    with AuthorizedSession(credentials) as session:
        response = session.get(base + "/purchases/subscriptionsv2/tokens/" + quote(token, safe=""), timeout=8)
        if response.status_code in (404, 410):
            return {}
        response.raise_for_status()
        return response.json()


def acknowledge(package, token):
    import google.auth
    from google.auth.transport.requests import AuthorizedSession
    credentials, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/androidpublisher"])
    url = ("https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" + quote(package, safe="")
           + "/purchases/subscriptions/" + PRODUCT + "/tokens/" + quote(token, safe="") + ":acknowledge")
    with AuthorizedSession(credentials) as session:
        session.post(url, json={}, timeout=8).raise_for_status()


def verify(body, package, enabled, now, problem, get=lookup, ack=acknowledge):
    if not package or not enabled:
        raise problem(503, "Premium is unavailable")
    wallet = body.get("wallet")
    if not isinstance(wallet, str) or not re.fullmatch(r"[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}", wallet):
        raise problem(400, "Invalid wallet")
    token = body.get("token")
    if token is None:
        return {"available": True, "seconds": 0}
    if not isinstance(token, str) or not 1 <= len(token) <= 4096:
        raise problem(400, "Invalid receipt")
    try:
        purchase = get(package, token)
    except Exception as exc:
        raise problem(503, "Subscription verification unavailable") from exc
    denied = {"available": True, "seconds": 0}
    if not purchase:
        return denied
    owner = purchase.get("externalAccountIdentifiers", {}).get("obfuscatedExternalAccountId")
    if owner != hashlib.sha256(wallet.encode()).hexdigest():
        raise problem(403, "Receipt belongs to another wallet")
    if purchase.get("subscriptionState") not in {"SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "SUBSCRIPTION_STATE_CANCELED"}:
        return denied
    expiries = []
    for line in purchase.get("lineItems", []):
        if line.get("productId") == PRODUCT and line.get("offerDetails", {}).get("basePlanId") == PLAN:
            try:
                expiry = datetime.fromisoformat(line["expiryTime"].replace("Z", "+00:00"))
                if expiry.tzinfo is not None:
                    expiries.append(expiry.timestamp())
            except (KeyError, ValueError, TypeError):
                continue
    seconds = min(LEASE_SECONDS, int(max(expiries, default=0) - now))
    if seconds <= 0:
        return denied
    state = purchase.get("acknowledgementState")
    if state == "ACKNOWLEDGEMENT_STATE_PENDING":
        try:
            ack(package, token)
        except Exception as exc:
            raise problem(503, "Google Play confirmation will retry") from exc
    elif state != "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED":
        return denied
    return {"available": True, "seconds": seconds}
