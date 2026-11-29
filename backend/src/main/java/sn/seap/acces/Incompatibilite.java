package sn.seap.acces;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

/** Paire de rôles qu'une même personne ne peut pas cumuler (sur le même nœud ou globalement). */
@Entity
@Table(name = "incompatibilite")
public class Incompatibilite extends EntiteOrganisation {
    @Enumerated(EnumType.STRING)
    @jakarta.persistence.Column(name = "role_a")
    private RoleMetier roleA;
    @Enumerated(EnumType.STRING)
    @jakarta.persistence.Column(name = "role_b")
    private RoleMetier roleB;
    private String portee = "MEME_NOEUD";
    private String motif;

    public boolean concerne(RoleMetier x, RoleMetier y) {
        return (roleA == x && roleB == y) || (roleA == y && roleB == x);
    }

    public RoleMetier getRoleA() { return roleA; }
    public void setRoleA(RoleMetier roleA) { this.roleA = roleA; }
    public RoleMetier getRoleB() { return roleB; }
    public void setRoleB(RoleMetier roleB) { this.roleB = roleB; }
    public String getPortee() { return portee; }
    public void setPortee(String portee) { this.portee = portee; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
}
