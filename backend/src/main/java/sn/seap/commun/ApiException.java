package sn.seap.commun;

/** Erreur fonctionnelle renvoyée au client avec un statut HTTP et un message en français. */
public class ApiException extends RuntimeException {
    private final int statut;

    public ApiException(int statut, String message) {
        super(message);
        this.statut = statut;
    }

    public int getStatut() { return statut; }

    public static ApiException introuvable(String quoi) { return new ApiException(404, quoi + " introuvable"); }
    public static ApiException interdit(String message) { return new ApiException(403, message); }
    public static ApiException invalide(String message) { return new ApiException(400, message); }
    public static ApiException conflit(String message) { return new ApiException(409, message); }
}
