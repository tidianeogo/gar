package sn.gar.performance;

/** Événement publié au changement de phase d'une campagne (le module Rédaction ouvre, rouvre ou fige ses documents). */
public record PhaseCampagneChangee(int campagne, String avant, String apres) {}
