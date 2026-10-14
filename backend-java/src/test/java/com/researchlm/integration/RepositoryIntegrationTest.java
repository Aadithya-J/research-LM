package com.researchlm.integration;

import com.researchlm.auth.domain.Role;
import com.researchlm.auth.infrastructure.persistence.UserEntity;
import com.researchlm.auth.infrastructure.persistence.UserRepository;
import com.researchlm.research.domain.Visibility;
import com.researchlm.research.infrastructure.persistence.entity.ProjectEntity;
import com.researchlm.research.infrastructure.persistence.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "RUN_TC_TESTS", matches = "true")
class RepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("researchlm")
            .withUsername("researchlm")
            .withPassword("researchlm");

    @DynamicPropertySource
    static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.url", postgres::getJdbcUrl);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Test
    void shouldPersistProjectForUser() {
        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail("integration@test.com");
        user.setDisplayName("Integration User");
        user.setRole(Role.USER);
        user.setActive(true);
        userRepository.save(user);

        ProjectEntity project = new ProjectEntity();
        project.setOwnerId(user.getId());
        project.setName("Integration Project");
        project.setDescription("Created in integration test");
        project.setVisibility(Visibility.PRIVATE);
        projectRepository.save(project);

        var projects = projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(user.getId());
        assertFalse(projects.isEmpty());
    }
}
