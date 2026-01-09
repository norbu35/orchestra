package dev.norbu.orchestra.service.storage;

import dev.norbu.orchestra.domain.model.Artifact;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

@Service
@Slf4j
public class ArtifactStorageService {

    private final Path artifactsDir;

    public ArtifactStorageService() {
        // Default to .orchestra/artifacts in the current working directory
        this.artifactsDir = Paths.get(".orchestra", "artifacts");
        initializeStorage();
    }

    private void initializeStorage() {
        try {
            if (!Files.exists(artifactsDir)) {
                Files.createDirectories(artifactsDir);
                log.info("Created artifact storage directory: {}", artifactsDir.toAbsolutePath());
            }
        } catch (IOException e) {
            log.error("Failed to initialize artifact storage", e);
        }
    }

    public void saveArtifact(Artifact artifact) {
        if (artifact.getName() == null || artifact.getContent() == null) {
            log.warn("Skipping storage for invalid artifact: {}", artifact.getId());
            return;
        }

        try {
            Path filePath = artifactsDir.resolve(artifact.getName());
            Files.writeString(filePath, artifact.getContent(), 
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            log.info("Wrote artifact {} to file system at {}", artifact.getName(), filePath);
        } catch (IOException e) {
            log.error("Failed to write artifact {} to filesystem", artifact.getName(), e);
        }
    }
}
