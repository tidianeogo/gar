package sn.seap.parametrage;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "parametre")
public class Parametre extends EntiteOrganisation {
    private String cle;
    private String valeur;
    private int version = 1;
    private LocalDate effetDu = LocalDate.now();
    private String modifiePar;
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public String getCle() { return cle; }
    public void setCle(String cle) { this.cle = cle; }
    public String getValeur() { return valeur; }
    public void setValeur(String valeur) { this.valeur = valeur; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public LocalDate getEffetDu() { return effetDu; }
    public void setEffetDu(LocalDate effetDu) { this.effetDu = effetDu; }
    public String getModifiePar() { return modifiePar; }
    public void setModifiePar(String modifiePar) { this.modifiePar = modifiePar; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime modifieLe) { this.modifieLe = modifieLe; }
}
