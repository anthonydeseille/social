package fr.deseille.social.questions;

import java.util.Locale;

/**
 * Étape du trajet d'une question, annoncée au client pendant le traitement ({@code POST
 * /api/questions/flux}) : la réponse peut prendre jusqu'à une minute.
 */
public enum EtapeQuestion {
    REFORMULATION,
    RECHERCHE,
    REDACTION;

    /** Nom envoyé au client : reformulation, recherche, redaction. */
    public String nom() {
        return name().toLowerCase(Locale.ROOT);
    }
}
