package net.yassine.ebankservice.repositories;

import net.yassine.ebankservice.entities.AccountOperation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AccountOperationRepository extends JpaRepository<AccountOperation, String> {
    List<AccountOperation> findByAccountIdOrderByDateDesc(String accountId);
}
