FROM rust:1.99-slim-trixie AS build
WORKDIR /src
COPY Cargo.toml Cargo.lock ./
COPY migrations migrations
COPY src src
ARG JOBS=2
RUN --mount=type=cache,target=/usr/local/cargo/registry --mount=type=cache,target=/src/target \
    cargo build --release --locked --jobs ${JOBS} && cp target/release/obdmain-server /server

FROM gcr.io/distroless/cc-debian13:nonroot
COPY --from=build /server /server
ENTRYPOINT ["/server"]
