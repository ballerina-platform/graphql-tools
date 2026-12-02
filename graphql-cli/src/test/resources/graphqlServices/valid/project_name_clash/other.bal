// Copyright (c) 2026 WSO2 LLC. (http://www.wso2.org). All Rights Reserved.
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
// http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerina/graphql;

listener graphql:Listener gql = new (9091);

service /books on gql {
    resource function get lowerCaseField() returns string {
        return "books";
    }
}

// Only the case differs from /books on the same listener, so the file names clash on a case-insensitive file system.
service /booKs on gql {
    resource function get mixedCaseField() returns string {
        return "booKs";
    }
}

// The port has no name, so the file is named after the base path only, the same as the root service in main.bal.
service /main on new graphql:Listener(true ? 9093 : 9095) {
    resource function get mainField() returns string {
        return "main";
    }
}
