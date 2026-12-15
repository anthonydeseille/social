package fr.deseille.social.questions;

/**
 * Le client ne suit plus la question (page fermée, connexion coupée) : le traitement s'arrête avant
 * l'étape suivante, pour ne pas payer une rédaction que personne ne lira.
 */
public class QuestionAbandonneeException extends RuntimeException {

    public QuestionAbandonneeException(Throwable cause) {
        super("Client parti", cause);
    }
}
