/*
 * Copyright (c) 2026 WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.graphql.generator;

import io.ballerina.graphql.cmd.Utils;
import io.ballerina.graphql.common.GraphqlTest;
import io.ballerina.graphql.common.TestUtils;
import io.ballerina.graphql.generator.client.GraphqlClientProject;
import io.ballerina.graphql.generator.client.generator.ClientCodeGenerator;
import io.ballerina.graphql.validator.QueryValidator;
import io.ballerina.projects.DiagnosticResult;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.nio.file.Path;
import java.util.List;

/**
 * Tests that the generated client compiles.
 */
public class ClientCompilationTest extends GraphqlTest {

    private static final String NO_URL = null;

    @DataProvider(name = "schemas")
    public Object[][] schemas() {
        return new Object[][]{
                {"specs", "schema.graphql", "queries/country-queries.graphql"},
                {"clientCompilation", "schema.graphql", "operations.graphql"}
        };
    }

    @Test(description = "Test that the generated client compiles", dataProvider = "schemas")
    public void testGeneratedClientCompiles(String directory, String schema, String document) throws Exception {
        Path specs = this.resourceDir.resolve(directory);
        Path packageRoot = TestUtils.createBallerinaPackage(this.tmpDir.resolve(directory));
        GraphqlClientProject project = new GraphqlClientProject("root", specs.resolve(schema).toString(),
                List.of(specs.resolve(document).toString()), null, packageRoot.toString());
        Utils.validateGraphqlProject(project);
        QueryValidator.getInstance().validate(project);

        TestUtils.writeSources(new ClientCodeGenerator().generateBalSources(project, NO_URL), packageRoot);

        DiagnosticResult diagnosticResult = TestUtils.getDiagnosticResult(packageRoot);
        Assert.assertTrue(diagnosticResult.errors().isEmpty(),
                "Unexpected compilation errors: " + diagnosticResult.errors());
    }
}
