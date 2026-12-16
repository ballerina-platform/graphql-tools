import ballerina/graphql;

# Client configuration details.
@display {label: "Connection Config"}
public type ConnectionConfig record {|
    *graphql:ClientConfiguration;
    # Headers sent with every request, such as an `Authorization` header or an API key
    map<string|string[]> headers?;
|};

public type CountryFilterInput record {|
    StringQueryOperatorInput? code?;
    StringQueryOperatorInput? continent?;
    StringQueryOperatorInput? currency?;
|};

public type StringQueryOperatorInput record {|
    string? eq?;
    string[]? 'in?;
    string? ne?;
    string[]? nin?;
    string? regex?;
|};

public type CountryResponse record {|
    *graphql:GenericResponseWithErrors;
    record {|
        record {|
            string? capital;
            string name;
        |}? country;
    |} data;
|};

public type CountriesResponse record {|
    *graphql:GenericResponseWithErrors;
    record {|
        record {|
            string name;
            record {|
                record {|
                    string name;
                |}[] countries;
            |} continent;
        |}[] countries;
    |} data;
|};

public type CombinedQueryResponse record {|
    *graphql:GenericResponseWithErrors;
    record {|
        record {|
            string name;
        |}? country;
        record {|
            string name;
            record {|
                record {|
                    record {|
                        string name;
                    |} continent;
                |}[] countries;
            |} continent;
        |}[] countries;
    |} data;
|};

public type NeighbouringCountriesResponse record {|
    *graphql:GenericResponseWithErrors;
    record {|
        record {|
            string name;
            record {|
                record {|
                    string name;
                |}[] countries;
            |} continent;
        |}[] countries;
    |} data;
|};
