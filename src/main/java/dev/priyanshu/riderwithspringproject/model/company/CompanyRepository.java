package dev.priyanshu.riderwithspringproject.model.company;

import jakarta.transaction.Transactional;
import org.springframework.data.repository.CrudRepository;

@Transactional
public interface CompanyRepository extends CrudRepository<Company, Long> {

  /**
   * @param name the company name.
   */
  Company findByName(String name);

  Company findByNameLike(String umbrella);
}
