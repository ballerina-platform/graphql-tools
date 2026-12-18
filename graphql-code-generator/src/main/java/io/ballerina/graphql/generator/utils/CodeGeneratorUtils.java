/*
 *  Copyright (c) 2022, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 *  WSO2 Inc. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.graphql.generator.utils;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static io.ballerina.graphql.generator.GraphqlProject.ROOT_PROJECT_NAME;

/**
 * Utility class for GraphQL code generation.
 */
public class CodeGeneratorUtils {
    private static final String MODULES_PATH = "/modules/";

    private static final String STAGING_DIRECTORY_PREFIX = ".graphql-tool-";
    private static final String STAGED_FILE_SEPARATOR = "-";
    // Not ".bal", so a staged file left behind by a killed run is never compiled.
    private static final String STAGED_FILE_SUFFIX = ".tmp";

    /**
     * Gets the path a generated source file is written to, without creating any directories.
     *
     * @param file       the source file
     * @param outputPath the target output path
     * @return the path of the file to be generated
     */
    public static Path resolveFilePath(GeneratedFile file, Path outputPath) {
        if (file.getModuleName().equals(ROOT_PROJECT_NAME)) {
            return outputPath.resolve(file.getFileName());
        }
        return outputPath.resolve(outputPath + MODULES_PATH + file.getModuleName() + "/" + file.getFileName());
    }

    /**
     * Gets the absolute file path of a given source file for code generation.
     *
     * @param file             the source file
     * @param outputPath       the target output path
     * @return                 the client file name of the client file to be generated
     */
    public static Path getAbsoluteFilePath(GeneratedFile file, Path outputPath) {
        Path filePath = resolveFilePath(file, outputPath);
        filePath.getParent().toFile().mkdirs();
        return filePath;
    }

    /**
     * Writes a file with content to specified {@code filePath}.
     *
     * @param filePath valid file path to write the content
     * @param content  content of the file
     * @throws IOException when a file operation fails
     */
    public static void writeFile(Path filePath, String content) throws IOException {
        try (FileWriter writer = new FileWriter(filePath.toString(), StandardCharsets.UTF_8)) {
            writer.write(content);
        }
    }

    /**
     * Writes the files of a run together (FF-8). Each file is first written to a staging directory in the output
     * path, and the files are moved into place only once all of them are written, so a failure while writing leaves
     * the existing files as they were. The staging directory is always removed.
     *
     * @param files      the content of each file, by the path it is written to
     * @param outputPath the output path the staging directory is created in, on the same file system as the files
     * @throws IOException when a file operation fails
     */
    public static void writeFiles(Map<Path, String> files, Path outputPath) throws IOException {
        if (files.isEmpty()) {
            return;
        }
        Files.createDirectories(outputPath);
        Path stagingDirectory = Files.createTempDirectory(outputPath, STAGING_DIRECTORY_PREFIX);
        try {
            Map<Path, Path> stagedFiles = new LinkedHashMap<>();
            for (Map.Entry<Path, String> file : files.entrySet()) {
                // Numbered, since two modules can each have a file of the same name.
                Path stagedFile = stagingDirectory.resolve(stagedFiles.size() + STAGED_FILE_SEPARATOR
                        + file.getKey().getFileName() + STAGED_FILE_SUFFIX);
                Files.writeString(stagedFile, file.getValue(), StandardCharsets.UTF_8);
                stagedFiles.put(stagedFile, file.getKey());
            }
            for (Map.Entry<Path, Path> stagedFile : stagedFiles.entrySet()) {
                moveIntoPlace(stagedFile.getKey(), stagedFile.getValue());
            }
        } finally {
            deleteDirectory(stagingDirectory);
        }
    }

    private static void moveIntoPlace(Path stagedFile, Path filePath) throws IOException {
        Files.createDirectories(filePath.toAbsolutePath().getParent());
        try {
            Files.move(stagedFile, filePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(stagedFile, filePath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteDirectory(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
