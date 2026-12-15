package fr.deseille.social.questions;

import fr.deseille.social.profil.ProfilSalarie;
import fr.deseille.social.questions.QuestionService.ReponseQuestion;
import io.micrometer.context.ContextSnapshotFactory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * {@code POST /api/questions} : réponse à la question d'un salarié selon son profil, fondée sur les
 * articles du Code du travail et de sa convention, avec citations. Comme pour le profil, la
 * question et le profil ne sont ni stockés ni journalisés.
 * <p>
 * {@code POST /api/questions/flux} : la même réponse, précédée de l'annonce de chaque étape (événements
 * {@code etape}, puis {@code reponse} ou {@code erreur}), pour que la page montre où en est une
 * question qui peut prendre une minute.
 */
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private static final Logger log = LoggerFactory.getLogger(QuestionController.class);

    /** Au-delà, le flux est fermé : une rédaction par un modèle local lent peut prendre plusieurs minutes. */
    static final Duration DELAI_FLUX = Duration.ofMinutes(10);

    private final QuestionService service;
    private final QuotaQuestions quota;
    private final DepensesJournalieres depenses;
    private final AsyncTaskExecutor executeur;
    /** Trace et observation de la requête reprises par le fil qui traite la question. */
    private final ContextSnapshotFactory contextes = ContextSnapshotFactory.builder().build();

    public QuestionController(QuestionService service, QuotaQuestions quota, DepensesJournalieres depenses,
                              @Qualifier("applicationTaskExecutor") AsyncTaskExecutor executeur) {
        this.service = service;
        this.quota = quota;
        this.depenses = depenses;
        this.executeur = executeur;
    }

    /**
     * Répond à la question, dans la limite du budget et du quota journaliers (429 au-delà, 503 si le
     * modèle est indisponible).
     */
    @PostMapping
    public ReponseQuestion repondre(@Valid @RequestBody QuestionSalarie demande) {
        depenses.verifier();
        quota.consommer();
        return service.repondre(demande.question(), demande.profil());
    }

    /**
     * Idem en flux d'événements. Demande invalide, budget ou quota atteint : réponse HTTP d'erreur,
     * avant tout événement ; échec pendant le traitement : événement {@code erreur} ({@code status},
     * {@code detail}), le flux étant déjà ouvert.
     */
    @PostMapping(path = "/flux", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter repondreEnFlux(@Valid @RequestBody QuestionSalarie demande) {
        depenses.verifier();
        quota.consommer();
        SseEmitter flux = new SseEmitter(DELAI_FLUX.toMillis());
        executeur.execute(contextes.captureAll().wrap(() -> diffuser(flux, demande)));
        return flux;
    }

    private void diffuser(SseEmitter flux, QuestionSalarie demande) {
        try {
            ReponseQuestion reponse = service.repondre(demande.question(), demande.profil(),
                    etape -> envoyer(flux, "etape", Map.of("etape", etape.nom())));
            envoyer(flux, "reponse", reponse);
        } catch (QuestionAbandonneeException e) {
            return;
        } catch (RuntimeException e) {
            try {
                envoyer(flux, "erreur", erreur(e));
            } catch (QuestionAbandonneeException parti) {
                return;
            }
        }
        flux.complete();
    }

    /** Statut et message pour le client, sans détail technique (ni question ni profil au journal). */
    private static ErreurFlux erreur(RuntimeException e) {
        if (e instanceof ErrorResponse reponse && reponse.getBody().getDetail() != null) {
            return new ErreurFlux(reponse.getStatusCode().value(), reponse.getBody().getDetail());
        }
        log.error("Échec du traitement d'une question ({})", e.getClass().getSimpleName(), e);
        return new ErreurFlux(HttpStatus.INTERNAL_SERVER_ERROR.value(), null);
    }

    private static void envoyer(SseEmitter flux, String evenement, Object donnees) {
        try {
            flux.send(SseEmitter.event().name(evenement).data(donnees, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            // Connexion fermée par le client, ou flux expiré
            throw new QuestionAbandonneeException(e);
        }
    }

    /** Événement {@code erreur} du flux : statut HTTP qu'aurait eu la réponse, et message pour le client. */
    record ErreurFlux(int status, String detail) {
    }

    public record QuestionSalarie(@NotBlank @Size(max = 1000) String question, @NotNull @Valid ProfilSalarie profil) {
    }
}
