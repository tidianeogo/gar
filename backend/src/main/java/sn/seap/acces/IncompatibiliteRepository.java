package sn.seap.acces;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IncompatibiliteRepository extends JpaRepository<Incompatibilite, UUID> {}
