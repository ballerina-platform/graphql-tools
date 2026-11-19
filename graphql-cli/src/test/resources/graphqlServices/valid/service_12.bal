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

public enum Genre {
    FICTION,
    SCIENCE
}

public distinct service class Author {
    resource function get name() returns string {
        return "WSO2";
    }
}

public distinct service class Magazine {
    resource function get title() returns string {
        return "Ballerina";
    }
}

public type SearchResult Author|Magazine;

public type BookInput record {|
    string title;
    Genre genre;
|};

public type Item distinct service object {
    resource function get id() returns string;
};

public distinct service class Book {
    *Item;

    resource function get id() returns string {
        return "1";
    }

    resource function get genre() returns Genre {
        return FICTION;
    }
}

service /library on new graphql:Listener(9090) {
    remote function addBook(BookInput book, graphql:Upload cover) returns Book {
        return new;
    }

    resource function subscribe books() returns stream<string> {
        return ["Ballerina"].toStream();
    }

    resource function get search(string text) returns SearchResult[] {
        return [];
    }

    resource function get items() returns Item[] {
        return [new Book()];
    }
}
