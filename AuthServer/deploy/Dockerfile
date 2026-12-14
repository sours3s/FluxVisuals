FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src
COPY AuthServer/*.csproj ./AuthServer/
RUN dotnet restore ./AuthServer/AuthServer.csproj -r linux-x64
COPY AuthServer/ ./AuthServer/
RUN dotnet publish ./AuthServer/AuthServer.csproj -c Release -r linux-x64 --self-contained true -o /out

FROM debian:bookworm-slim AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates libicu72 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /out/ .
ENV ASPNETCORE_URLS=http://0.0.0.0:5001
EXPOSE 5001
ENTRYPOINT ["./AuthServer"]
