// Lecture du flux de /api/questions/flux (événements « etape », puis « reponse » ou « erreur ») et
// libellé de chaque étape (fonctions pures, testées par src/test/js/flux.test.js).
"use strict";

(function (racine) {
  const ETAPES = {
    reformulation: "Analyse de votre question…",
    recherche: "Recherche des articles dans le Code du travail et votre convention…",
    redaction: "Rédaction de la réponse à partir des articles trouvés, cela peut prendre jusqu'à une minute…"
  };

  /** Message d'attente d'une étape (une étape inconnue garde un message générique). */
  function libelleEtape(etape) {
    return ETAPES[etape] || "Traitement en cours…";
  }

  /**
   * Lecteur de flux : ajouter(morceau) renvoie les événements complets reçus jusque-là,
   * [{ nom, donnees }], données JSON analysées ; un événement coupé entre deux morceaux attend la suite.
   */
  function lecteur() {
    let tampon = "";
    return {
      ajouter(morceau) {
        tampon += morceau;
        const blocs = tampon.split(/\r?\n\r?\n/);
        tampon = blocs.pop();
        return blocs.map(evenement).filter(Boolean);
      }
    };
  }

  function evenement(bloc) {
    let nom = "message";
    const donnees = [];
    for (const ligne of bloc.split(/\r?\n/)) {
      const deuxPoints = ligne.indexOf(":");
      if (deuxPoints <= 0) continue; // ligne vide ou commentaire
      const champ = ligne.slice(0, deuxPoints);
      const valeur = ligne.slice(deuxPoints + 1).replace(/^ /, "");
      if (champ === "event") nom = valeur;
      else if (champ === "data") donnees.push(valeur);
    }
    if (!donnees.length) return null;
    try {
      return { nom: nom, donnees: JSON.parse(donnees.join("\n")) };
    } catch {
      return null;
    }
  }

  const Flux = { lecteur: lecteur, libelleEtape: libelleEtape };
  if (typeof module !== "undefined" && module.exports) {
    module.exports = Flux;
  } else {
    racine.Flux = Flux;
  }
})(this);
