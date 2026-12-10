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

package io.ballerina.graphql.generator;

import io.ballerina.graphql.common.GraphqlTest;
import io.ballerina.graphql.common.TestUtils;
import io.ballerina.graphql.generator.client.GraphqlClientProject;
import io.ballerina.graphql.generator.client.generator.ClientCodeGenerator;
import io.ballerina.graphql.generator.utils.GeneratedFile;
import io.ballerina.graphql.generator.utils.GeneratedFile.GenFileType;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Paths;
import java.util.List;

/**
 * Tests the files the client code generator returns.
 */
public class ClientCodeGeneratorTest extends GraphqlTest {

    @Test(description = "Test that the client generator returns the client, types and config files")
    public void testGenerateBalSources() throws Exception {
        List<GeneratedFile> files = generate("graphql.config.yaml");

        Assert.assertEquals(files.size(), 3);
        assertFile(files.get(0), ClientCodeGenerator.CLIENT_FILE_NAME, GenFileType.GEN_SRC);
        assertFile(files.get(1), ClientCodeGenerator.TYPES_FILE_NAME, GenFileType.MODEL_SRC);
        assertFile(files.get(2), ClientCodeGenerator.CONFIG_FILE_NAME, GenFileType.CONFIG_SRC);
        Assert.assertTrue(files.get(2).getContent().contains("configurable string serviceUrl = ?;"));
    }

    @Test(description = "Test that the endpoint URL becomes the default service URL")
    public void testGenerateBalSourcesWithEndpointUrl() throws Exception {
        List<GeneratedFile> files = generate("graphql-config-with-auth-client-config.yaml");

        Assert.assertTrue(files.get(2).getContent()
                .contains("configurable string serviceUrl = \"http://localhost:9090/graphql\";"));
    }

    private List<GeneratedFile> generate(String configFile) throws Exception {
        List<GraphqlClientProject> projects = TestUtils.getValidatedMockProjects(
                this.resourceDir.resolve(Paths.get("specs", configFile)).toString(), this.tmpDir);
        return new ClientCodeGenerator().generateBalSources(projects.get(0));
    }

    private static void assertFile(GeneratedFile file, String fileName, GenFileType type) {
        Assert.assertEquals(file.getFileName(), fileName);
        Assert.assertEquals(file.getType(), type);
    }
}
