from dataclasses import dataclass


@dataclass
class ReviewerGroup:
    """Reviewer group domain model."""

    id: str
    name: str
    quorum_size: int = 1
