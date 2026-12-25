'use strict';
// Remplace @firestone-hs/reference-data (MIT) : seulement ce que le simulateur utilise.
const GameTag = require('../gametag.json');
const getEffectiveTechLevel = (c, all) => {
  if (!c) return 1; if (c.techLevel) return c.techLevel;
  const p = c.battlegroundsPremiumDbfId && all.getCardFromDbfId(c.battlegroundsPremiumDbfId);
  return (p && p.techLevel) || 1;
};
class Cards {
  constructor(list) { this.list = list; this.byId = new Map(list.map((c) => [c.id, c])); this.byDbf = new Map(list.map((c) => [c.dbfId, c])); }
  getCard(id) { return this.byId.get(id); }
  getCardFromDbfId(d) { return this.byDbf.get(d); }
  getCards() { return this.list; }
}
module.exports = { GameTag, getEffectiveTechLevel, Cards };
