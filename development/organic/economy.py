"""Estimate marginal milestone costs from the shipped configuration. Run from any directory."""
from pathlib import Path
import json, math
asset=Path(__file__).resolve().parents[2]/'app/src/main/assets/balance/tessel_balance.json'
cfg=json.loads(asset.read_text()); p=cfg['permanent']; o=cfg['organic']
def price(n, settings):return settings['base']+n*settings['linear']+n*n//settings['quadraticDivisor']
def discount(n,cap,rank):
    bp=cap*rank//(rank+p['accountBonuses']['halfRank'])
    return (n*(10000-bp)+9999)//10000
def general(layers, organic=True):
    gold=gems=0
    for layer in range(layers):
        for track in range(7):
            gems+=math.ceil((o["generalGemPercent"] if organic else 100)/100*discount(price(layer,p['layerGems']),p['accountBonuses']['refreshCeilingBp'],layer*8+8*(track>4)))
            for rank in range(layer*8,layer*8+8):
                gold+=math.ceil((o["generalGoldPercent"] if organic else 100)/100*discount(price(rank,p['repeatGold']),p['accountBonuses']['tradeCeilingBp'],rank if track==6 else layer*8))
    return gold,gems
def mastery(tier,num):
    m=p['mastery'];per=m['ranksPerLayer']
    return 3*(sum(o['firstMasteryGateGems'] if i==0 else m['gateBase']+m['gateStep']*i+i*i//m['gateQuadraticDivisor']+tier for i in range(math.ceil(num/per)))+
              sum(m['rankBase']+i//m['rankPriceInterval']+i//per for i in range(num)))
def ability(drone,ranks):
    b=cfg['abilities']['prices']['DRONE' if drone else 'STANDARD']
    return sum((b['first'] if n==1 else b['second'] if n==2 else b['third']+(n-3)//b['linearDivisor']+(n-3)**2//b['quadraticDivisor']) for n in range(1,ranks+1))
threshold=o['tankRequiredRanks'];rank=o['abilityMilestone'];root=o['rootGems'];core=o['coreGems']
rows=[('Ten-layer proposal',*general(10,False)),('General eligibility',*general(o['generalRequiredLayers'])),('Full general cycle',*general(o['generalCycleLayers'])),
      ('First Twin prestige',0,core+root+mastery(1,threshold)+ability(False,rank)),
      ('Repeat Twin after reset',0,mastery(1,threshold)),('Three Twin prestiges',0,core+root+3*mastery(1,threshold)+ability(False,rank)),
      ('Twin + Machine + Overseer first prestige',0,core+4*root+2*(mastery(1,threshold)+ability(False,rank))+mastery(2,threshold)+ability(True,rank)),
      ('Max out all Twin mastery and ability ranks first',0,core+root+mastery(1,64)+ability(False,96))]
print('scenario,gold,gems,beginner_runs,intermediate_runs,experienced_runs')
for label,g,c in rows:
    runs=[]
    for victory_rate,gems_per_win,gold_per_win,gold_per_loss in [(.15,1,175,25),(.45,2,175,55),(.75,4,175,85)]:
        runs.append(math.ceil(max(c/(victory_rate*gems_per_win),g/(victory_rate*gold_per_win+(1-victory_rate)*gold_per_loss))))
    print(','.join(map(str,(label,g,c,*runs))))
