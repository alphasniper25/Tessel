"""One-time Google Play consumables for the account service (independent of multiplayer)."""
import hashlib
import re
from contextlib import closing
from urllib.parse import quote

PACKS = {
    "tessel_coins_50": (50, 0), "tessel_gems_2": (0, 2),
    "tessel_coins_275": (275, 0), "tessel_gems_12": (0, 12),
    "tessel_coins_575": (575, 0), "tessel_gems_25": (0, 25),
    "tessel_coins_960": (960, 0), "tessel_gems_42": (0, 42),
    "tessel_coins_1900": (1900, 0), "tessel_gems_82": (0, 82),
    "tessel_coins_3400": (3400, 0), "tessel_gems_150": (0, 150),
    "tessel_coins_500": (500, 0), "tessel_gems_8": (0, 8),
    "tessel_coins_2750": (2750, 0), "tessel_gems_45": (0, 45),
    "tessel_coins_5750": (5750, 0), "tessel_gems_96": (0, 96),
    "tessel_coins_9600": (9600, 0), "tessel_gems_160": (0, 160),
    "tessel_coins_19000": (19000, 0), "tessel_gems_320": (0, 320),
    "tessel_coins_34000": (34000, 0), "tessel_gems_575": (0, 575),
}
SCHEMA = """CREATE TABLE IF NOT EXISTS play_receipt(
 token TEXT PRIMARY KEY, wallet TEXT NOT NULL, coins INTEGER NOT NULL, gems INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS play_wallet ON play_receipt(wallet);"""


def lookup(package, token):
    import google.auth
    from google.auth.transport.requests import AuthorizedSession
    credentials, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/androidpublisher"])
    url = ("https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"
           + quote(package, safe="") + "/purchases/productsv2/tokens/" + quote(token, safe=""))
    with AuthorizedSession(credentials) as session:
        response = session.get(url, timeout=8)
        response.raise_for_status()
        return response.json()


def totals(db, wallet):
    coins, gems = db.execute("SELECT COALESCE(SUM(coins),0),COALESCE(SUM(gems),0) "
                             "FROM play_receipt WHERE wallet=?", (wallet,)).fetchone()
    return {"coins": coins, "gems": gems}


def process(connect, body, package, verify, problem):
    wallet, token = body.get("wallet"), body.get("token")
    if not package:
        raise problem(503, "Play purchases are unavailable")
    if not isinstance(wallet, str) or not re.fullmatch(r"[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}", wallet):
        raise problem(400, "Invalid wallet")
    wallet = hashlib.sha256(wallet.encode()).hexdigest()
    if token is not None and (not isinstance(token, str) or not 1 <= len(token) <= 4096):
        raise problem(400, "Invalid receipt")
    with closing(connect()) as db:
        if token is None:
            return totals(db, wallet)
        key = hashlib.sha256((package + "/" + token).encode()).hexdigest()
        prior = db.execute("SELECT wallet FROM play_receipt WHERE token=?", (key,)).fetchone()
        if prior:
            if prior[0] != wallet:
                raise problem(403, "Receipt belongs to another wallet")
            return totals(db, wallet)
        try:
            purchase = verify(package, token)
        except Exception as exc:
            raise problem(503, "Purchase verification unavailable") from exc
        if purchase.get("obfuscatedExternalAccountId") != wallet:
            raise problem(403, "Receipt belongs to another wallet")
        if purchase.get("purchaseStateContext", {}).get("purchaseState") != "PURCHASED":
            raise problem(409, "Payment has not completed")
        lines = purchase.get("productLineItem", [])
        if len(lines) != 1 or lines[0].get("productId") not in PACKS:
            raise problem(400, "Unknown currency pack")
        offer = lines[0].get("productOfferDetails", {})
        qty = offer.get("quantity")
        if type(qty) is not int or not 1 <= qty <= 999 or offer.get("consumptionState") != "CONSUMPTION_STATE_YET_TO_BE_CONSUMED":
            raise problem(409, "Receipt is not available")
        coins, gems = PACKS[lines[0]["productId"]]
        db.execute("BEGIN IMMEDIATE")
        db.execute("INSERT OR IGNORE INTO play_receipt VALUES(?,?,?,?)", (key, wallet, qty * coins, qty * gems))
        result = totals(db, wallet)
        db.commit()
        return result
