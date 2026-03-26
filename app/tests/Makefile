.PHONY: build-grpc

build-grpc:
	@echo "Generating gRPC Python code..."
	uv run python -m grpc_tools.protoc \
		--grpc_python_out=./proto \
		--python_out=./proto \
		-I ./proto-def \
		--pyi_out=./proto \
		./proto-def/events.proto

	uv run python -m grpc_tools.protoc \
		--grpc_python_out=./proto \
		--python_out=./proto \
		-I ./proto-def \
		--pyi_out=./proto \
		./proto-def/features.proto


	@echo "Fixing imports in generated files..."
	sed -i '' 's/import events_pb2 as events__pb2/import proto.events_pb2 as events__pb2/g' ./proto/events_pb2_grpc.py 2>/dev/null || \
	sed -i 's/import events_pb2 as events__pb2/import proto.events_pb2 as events__pb2/g' ./proto/events_pb2_grpc.py

	sed -i '' 's/import features_pb2.py as feature__pb2/import proto.feature_pb2 as feature__pb2/g' ./proto/feature_pb2_grpc.py 2>/dev/null || \
	sed -i 's/import features_pb2 as features__pb2/import proto.features_pb2 as features__pb2/g' ./proto/features_pb2_grpc.py


	@echo "gRPC generation and import fix completed."