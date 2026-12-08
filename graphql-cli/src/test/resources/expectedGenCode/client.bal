import ballerina/graphql;

public isolated client class GraphqlClient {
    final graphql:Client graphqlClient;

    public isolated function init(string serviceUrl, ConnectionConfig config = {}) returns graphql:ClientError? {
        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
    }

    remote isolated function country(string code) returns CountryResponse|graphql:ClientError {
        string document = string `query country($code: ID!) {
  country(code: $code) {
    capital
    name
  }
}`;
        return self.graphqlClient->query(document, {"code": code});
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
        return self.graphqlClient->query(document, {"filter": filter});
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
        return self.graphqlClient->query(document, {"code": code, "filter": filter});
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
        return self.graphqlClient->query(document);
    }
}

isolated function toClientConfiguration(ConnectionConfig config) returns graphql:ClientConfiguration {
    var {http1Settings, ...otherSettings} = config;
    graphql:ClientConfiguration clientConfig = {...otherSettings};
    if http1Settings is ClientHttp1Settings {
        clientConfig.http1Settings = {...http1Settings};
    }
    return clientConfig;
}
