# Ballerina GraphQL CLI tool

Maintain the source code for GraphQL related tools.

[![Build master](https://github.com/ballerina-platform/graphql-tools/actions/workflows/build-timestamped-master.yml/badge.svg)](https://github.com/ballerina-platform/graphql-tools/actions/workflows/build-timestamped-master.yml)
[![GitHub Last Commit](https://img.shields.io/github/last-commit/ballerina-platform/graphql-tools.svg)](https://github.com/ballerina-platform/graphql-tools/commits/master)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![codecov](https://codecov.io/gh/ballerina-platform/graphql-tools/branch/main/graph/badge.svg)](https://codecov.io/gh/ballerina-platform/graphql-tools)

The `bal graphql` tool works in both directions between GraphQL and Ballerina:

1. **Schema generation:** generate the GraphQL schema (SDL) of the GraphQL services in a Ballerina file, package or module.
2. **Service generation:** generate a Ballerina GraphQL service from a GraphQL schema.
3. **Client generation:** generate a Ballerina GraphQL client from a GraphQL schema and GraphQL documents (queries and mutations).

Service and client generation are configured with a `balGraphQL.toml` file.

> **Note:** The tool needs Ballerina 2201.14.x or later.

```
bal graphql <service.bal | package-directory | module-directory>
            [-o | --output <output>]
            [--service <service-base-path>]
            [--force]
            [-n | --dry-run]

bal graphql <balGraphQL.toml>
            [-o | --output <output>]
            [--mode <client|service>]
            [--module <module-name>]
            [--object-type <service|record>]
            [--service-name <service-name>]
            [--merge]
            [--license <license-file-path>]
            [--force]
            [-n | --dry-run]
```

Run `bal graphql --help` for the full list of options and examples.

## Schema generation

Generate the GraphQL schema of each GraphQL service in the input.

```
bal graphql <service.bal | package-directory | module-directory> [-o <output>] [--service <service-base-path>]
```

| Input | What is read |
|---|---|
| A standalone `.bal` file | the services in that file |
| A package directory | the services in every file of the default module |
| A module directory (`modules/<name>`) | the services in that module |
| A package of a workspace | the services in the default module of that package |

- A `.bal` file inside a package is rejected. Give the package directory instead.
- A package needs a `Dependencies.toml`, so run `bal build` first. The tool uses the locked dependency versions and never updates them.
- Services in the `tests` directory are not included.

| Option | Description |
|---|---|
| `-o, --output <output>` | Directory to write the schema files to. Defaults to the current directory. |
| `--service <service-base-path>` | Generate only the services with this base path, e.g. `/graphql`, or `/` for the root path. Every service with that base path is generated. |

For example:

```
bal graphql ./shop -o ./schemas
bal graphql service.bal --service /graphql
```

### Schema file names

Each schema file is named after the service itself, so a service keeps its file name when the services are reordered or new ones are added:

```
schema_<base path>_<port or listener>.graphql
```

The schema is generated without running the service, so the port is named as it is written in the code:

| Service | Schema file |
|---|---|
| `service /graphql on new graphql:Listener(9090)` | `schema_graphql_9090.graphql` |
| `service /graphql on new graphql:Listener(port)` | `schema_graphql_port.graphql` |
| `service /graphql on gql` (a listener variable) | `schema_graphql_gql.graphql` |
| `service /shop/books on new graphql:Listener(9090)` | `schema_shop_books_9090.graphql` |
| `service / on new graphql:Listener(9090)` (root service) | `schema_9090.graphql` |
| `graphql:Service svc = service object {...}` (service object) | `schema_svc.graphql` |
| `new graphql:Listener(check getPort())` | `..._getPort.graphql` |
| `new graphql:Listener(config.port)` | `..._config_port.graphql` |
| `new graphql:Listener(port + 1)` | `..._port_plus_1.graphql` |

If the port is an expression with no name, such as `isProduction ? 443 : 9090`, the file is named after the base path only, and the tool prints a warning. Define the port as a configurable or a variable to give it a stable name. If two services still get the same file name, a number is added to the second one (`_1`), so no schema is lost.

## The balGraphQL.toml file

Service and client generation read a `balGraphQL.toml` file. The `[schema]` section says where the GraphQL schema comes from, with `source` set to one of `file`, `url` or `introspection`:

```toml
# A schema file. The path is relative to the balGraphQL.toml file.
[schema]
source = "file"
path = "./schema.graphql"
```

```toml
# A schema file hosted at a URL.
[schema]
source = "url"
url = "https://example.com/schema.graphql"

[schema.headers]
Authorization = "Bearer <token>"
```

```toml
# A GraphQL endpoint that answers introspection queries.
[schema]
source = "introspection"
endpoint = "https://example.com/graphql"

[schema.headers]
Authorization = "Bearer <token>"
```

- `[schema.headers]` is optional. Its values are sent with the request for a `url` or `introspection` schema.
- An `http://` URL works, but the tool warns that the headers are sent unencrypted. Use `https://` when the server supports it.

## Service generation

Generate a Ballerina GraphQL service from the schema in a `balGraphQL.toml` file.

```
bal graphql balGraphQL.toml --mode service
```

The tool writes `types.bal` and `service.bal` into the Ballerina package given with `-o` (the current directory by default). The output directory must be the root of a Ballerina package.

| Option | Description |
|---|---|
| `-o, --output <output>` | Root of the Ballerina package to write to. Defaults to the current directory. |
| `--mode <client\|service>` | `service` for service generation. When not given, it is `client` if `documents` is configured, otherwise `service`. |
| `--module <module-name>` | Module of the package to write to. Defaults to the default module. The module is created if it does not exist. |
| `--object-type <service\|record>` | Generate GraphQL object types as service objects (default) or as records. |
| `--service-name <service-name>` | Base name of the generated service, e.g. `orders` gives `OrdersService`. Defaults to the schema file name, or for a `url` or `introspection` schema, the module or package name. |
| `--merge` | Merge into the files that already exist instead of overwriting them (see below). |
| `--license <license-file-path>` | Add the content of a file, such as a copyright notice, at the top of each generated file. It can only contain comment lines and blank lines. |

### ID types

A GraphQL `ID` is generated as a `string` by default. Use `[[id-types]]` entries to choose another type for a field or an argument:

```toml
[[id-types]]
field = "Profile.id"
type = "int"

[[id-types]]
field = "Query.profile.id"
type = "uuid:Uuid"
```

- `field` is `Type.field` for a field, or `Type.field.argument` for an argument.
- `type` is one of `string`, `int`, `float`, `decimal` or `uuid:Uuid`.
- Each `[[id-types]]` is a separate entry, so the dot is part of the quoted value, never of the key.

### DataLoaders

Use `[[dataloaders]]` entries to generate a resolver that loads its value through a GraphQL DataLoader:

```toml
[[dataloaders]]
field = "Query.profile"
loader = "profileLoader"
```

The tool registers a DataLoader named `profileLoader` for the field, generates the batch function `profileLoader`, and makes the resolver read the value from it.

### Regenerating a service with --merge

After the schema changes, use `--merge` to regenerate the service without losing the resolvers already implemented:

```
bal graphql balGraphQL.toml --mode service --merge
```

- Resolvers that already exist are kept as they are.
- Resolvers for new fields are added.
- Resolvers whose signature no longer matches the schema are reported.
- Records, enums and unions in the schema are regenerated, so edits to them are lost.

`--merge` cannot be used with `--license`.

## Client generation

Generate a Ballerina GraphQL client for the queries and mutations in GraphQL documents. Add the documents to the `balGraphQL.toml` file:

```toml
documents = ["./queries/countries.graphql"]

[schema]
source = "file"
path = "./schema.graphql"
```

```
bal graphql balGraphQL.toml --mode client
```

The tool writes four files into the Ballerina package given with `-o` (the current directory by default). Use `--module` to write the client to a module of the package.

| File | Contents |
|---|---|
| `client.bal` | The `GraphqlClient` class, with one remote function for each query or mutation, named after the operation. |
| `documents.bal` | The GraphQL document of each operation, as a constant named `BAL_GEN_<operation>`. |
| `types.bal` | The `ConnectionConfig` record (every field of `graphql:ClientConfiguration`, such as `timeout`, `auth` and `retryConfig`, plus `headers`), and the input types, enums and response records the operations use. |
| `config.bal` | The `serviceUrl` configurable, the URL of the GraphQL service. |

> **Note:** A client generated by an earlier version also had `utils.bal` and `config_types.bal`. Delete them when you regenerate the client.

### Using the client

```ballerina
import ballerina/io;

public function main() returns error? {
    GraphqlClient graphqlClient = check new (serviceUrl, {
        headers: {"Authorization": "Bearer <token>"}
    });
    CountriesResponse response = check graphqlClient->countries();
    io:println(response.data.countries);
}
```

- **Service URL:** `serviceUrl` has no default. Set it in `Config.toml`, which also lets each environment use its own URL:

  ```toml
  serviceUrl = "https://example.com/graphql"
  ```

- **Headers:** the `headers` of the `ConnectionConfig` are sent with every request. Use them for an `Authorization` header or an API key. The `[schema.headers]` in `balGraphQL.toml` are only used to fetch the schema.

### Generated types

- GraphQL enums become Ballerina enums.
- An input field that is nullable or has a default value is optional. It is only sent when it is set, so the server applies its own default.
- An operation variable with a default value gets it as its parameter default, e.g. `$limit: Int = 10` gives `int? 'limit = 10`. A nullable variable without one defaults to `()`, which is sent as `null`.
- A response field under `@include` or `@skip` is optional, as the server may leave it out of the response.
- Custom scalars become `anydata`.

Every operation needs a name, which is used as the name of its remote function. An operation cannot be named `init`, as the client already has an `init` function. The response type of an operation is named after it (`country` gives `CountryResponse`), so it must not clash with another operation's response type or with a generated input type or enum.

Not supported yet: subscriptions, and selecting the fields of a specific type of an interface or union (`... on User`).

> **Note:** The `graphql.config.yaml` file is deprecated. Use a `balGraphQL.toml` file instead.

## Writing files

- **Existing files:** if the generated files already exist, the tool lists them and asks `Overwrite these file(s)? [y/N]` (or `Merge these file(s)? [y/N]` with `--merge`). Use `--force` to overwrite or merge without asking. When the tool cannot ask, for example in CI, it fails unless `--force` is given.
- **Dry run:** use `-n` or `--dry-run` to see the files that would be created, overwritten or merged, without writing anything.
- Every check runs before anything is written, so a failed run leaves the output directory as it was.

| Exit code | Meaning |
|---|---|
| 0 | The run succeeded, or a dry run passed every check. |
| 1 | The run failed, for example because of invalid input content or a file that could not be written. |
| 2 | Invalid command, such as an unknown flag, a missing input or an invalid value. |
| 3 | Invalid target, such as a `.bal` file inside a package or a directory that is not a package or module. |
| 4 | Existing files were not overwritten, because the answer was no or the tool could not ask. |

## Building from the Source

### Setting Up the Prerequisites

1. Download and install Java SE Development Kit (JDK) version 25. You can install either [OpenJDK](https://adoptopenjdk.net/) or [Oracle](https://www.oracle.com/java/technologies/downloads/).

   > **Note:** Set the JAVA_HOME environment variable to the path name of the directory into which you installed JDK.

2. Download and install [Ballerina](https://ballerina.io/downloads/) 2201.14.x, which the tool needs to run.

3. Export GitHub Personal access token with read package permissions as follows,
   ```
   export packageUser=<Username>
   export packagePAT=<Personal access token>
   ```

### Building the Source

Execute the commands below to build from the source.

1. To build the library:

        ./gradlew clean build

2. To run the integration tests:

        ./gradlew clean test

3. To build the module without the tests:

        ./gradlew clean build -x test

## Contributing to Ballerina

As an open-source project, Ballerina welcomes contributions from the community.

For more information, go to the [contribution guidelines](https://github.com/ballerina-platform/ballerina-lang/blob/master/CONTRIBUTING.md).

## Code of Conduct

All contributors are encouraged to read the [Ballerina Code of Conduct](https://ballerina.io/code-of-conduct).

## Useful Links

* Discuss the code changes of the Ballerina project in [ballerina-dev@googlegroups.com](mailto:ballerina-dev@googlegroups.com).
* Chat live with us via our [Discord server](https://discord.gg/ballerinalang).
* Post all technical questions on Stack Overflow with the [#ballerina](https://stackoverflow.com/questions/tagged/ballerina) tag.
