// Tests de la lecture du flux des questions (src/main/resources/static/flux.js), sans navigateur :
// node src/test/js/flux.test.js (lancé par le CI).
"use strict";

const assert = require("assert");
const path = require("path");
const Flux = require(path.join(__dirname, "../../main/resources/static/flux.js"));

const tests = {
  "étapes puis réponse, au format envoyé par le serveur"() {
    const lecteur = Flux.lecteur();
    const evenements = lecteur.ajouter('event:etape\ndata:{"etape":"reformulation"}\n\n'
      + 'event:etape\ndata:{"etape":"recherche"}\n\nevent:reponse\ndata:{"passages":[]}\n\n');
    assert.deepStrictEqual(evenements, [
      { nom: "etape", donnees: { etape: "reformulation" } },
      { nom: "etape", donnees: { etape: "recherche" } },
      { nom: "reponse", donnees: { passages: [] } }
    ]);
  },

  "événement coupé entre deux morceaux : rendu une fois complet"() {
    const lecteur = Flux.lecteur();
    assert.deepStrictEqual(lecteur.ajouter('event:reponse\ndata:{"texte":"débu'), []);
    assert.deepStrictEqual(lecteur.ajouter('t"}\n'), []);
    assert.deepStrictEqual(lecteur.ajouter('\nevent:etape\n'), [{ nom: "reponse", donnees: { texte: "début" } }]);
  },

  "fins de ligne CRLF, espace après les deux-points, commentaire ignoré"() {
    const lecteur = Flux.lecteur();
    assert.deepStrictEqual(lecteur.ajouter(': ping\r\n\r\nevent: erreur\r\ndata: {"status":503}\r\n\r\n'),
      [{ nom: "erreur", donnees: { status: 503 } }]);
  },

  "données JSON illisibles : événement ignoré"() {
    assert.deepStrictEqual(Flux.lecteur().ajouter("event:etape\ndata:{pas du json\n\n"), []);
  },

  "libellés des étapes, et étape inconnue"() {
    assert.match(Flux.libelleEtape("recherche"), /Recherche des articles/);
    assert.match(Flux.libelleEtape("redaction"), /Rédaction/);
    assert.strictEqual(Flux.libelleEtape("autre"), "Traitement en cours…");
  }
};

let echecs = 0;
for (const [nom, test] of Object.entries(tests)) {
  try {
    test();
    console.log("ok - " + nom);
  } catch (e) {
    echecs++;
    console.log("ÉCHEC - " + nom + "\n" + e.message);
  }
}
if (echecs) {
  console.log(echecs + " échec(s)");
  process.exit(1);
}
