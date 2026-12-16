import ballerina/graphql;

public isolated client class GraphqlClient {
    final graphql:Client graphqlClient;
    final readonly & map<string|string[]> headers;

    public isolated function init(string serviceUrl, ConnectionConfig config = {}) returns graphql:ClientError? {
        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
        self.headers = (config?.headers ?: {}).cloneReadOnly();
    }

    remote isolated function country(string code) returns CountryResponse|graphql:ClientError {
        string document = string `query country($code: ID!) {
  country(code: $code) {
    capital
    name
  }
}`;
        return self.graphqlClient->query(document, {"code": code}, headers = self.headers);
    }

    remote isolated function countries(CountryFilterInput? filter = ()) returns CountriesResponse|graphql:ClientError {
        string document = string `query countries($filter: CountryFilterInput) {
  countries(filter: $filter) {
    name
    continent {
      countries {
        name
      }
    }
  }
}`;
        map<anydata> variables = {};
        if filter !is () {
            variables["filter"] = filter;
        }
        return self.graphqlClient->query(document, variables, headers = self.headers);
    }

    remote isolated function combinedQuery(string code, CountryFilterInput? filter = ()) returns CombinedQueryResponse|graphql:ClientError {
        string document = string `query combinedQuery($code: ID!, $filter: CountryFilterInput) {
  country(code: $code) {
    name
  }
  countries(filter: $filter) {
    name
    continent {
      countries {
        continent {
          name
        }
      }
    }
  }
}`;
        map<anydata> variables = {"code": code};
        if filter !is () {
            variables["filter"] = filter;
        }
        return self.graphqlClient->query(document, variables, headers = self.headers);
    }

    remote isolated function neighbouringCountries() returns NeighbouringCountriesResponse|graphql:ClientError {
        string document = string `query neighbouringCountries {
  countries(filter: {code : {eq : "LK"}}) {
    name
    continent {
      countries {
        name
      }
    }
  }
}`;
        return self.graphqlClient->query(document, headers = self.headers);
    }
}

isolated function toClientConfiguration(ConnectionConfig config) returns graphql:ClientConfiguration {
    var {http1Settings, headers: _, ...otherSettings} = config;
    graphql:ClientConfiguration clientConfig = {...otherSettings};
    if http1Settings is ClientHttp1Settings {
        clientConfig.http1Settings = {...http1Settings};
    }
    return clientConfig;
}
