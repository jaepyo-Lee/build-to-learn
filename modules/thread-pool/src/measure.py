"""I/O 대기 작업을 순차, 스레드풀, 비동기 방식으로 비교한다."""

import argparse
import asyncio
import statistics
import time
from concurrent.futures import ThreadPoolExecutor


def 순차_처리(작업수: int, 대기시간: float) -> list[int]:
    """모든 작업을 한 번에 하나씩 처리한다."""
    결과 = []
    for 작업번호 in range(작업수):
        time.sleep(대기시간)
        결과.append(작업번호)
    return 결과


def 스레드풀_처리(
    작업수: int, 대기시간: float, 스레드수: int
) -> list[int]:
    """스레드풀에서 I/O 대기 작업을 동시에 처리한다."""

    def 작업(작업번호: int) -> int:
        time.sleep(대기시간)
        return 작업번호

    with ThreadPoolExecutor(max_workers=스레드수) as 실행기:
        결과 = list(실행기.map(작업, range(작업수)))
    return 결과


async def 비동기_작업(
    작업번호: int, 대기시간: float, 제한: asyncio.Semaphore | None
) -> int:
    if 제한 is None:
        await asyncio.sleep(대기시간)
    else:
        async with 제한:
            await asyncio.sleep(대기시간)
    return 작업번호


async def 비동기_처리_내부(
    작업수: int, 대기시간: float, 동시수: int | None
) -> list[int]:
    제한 = asyncio.Semaphore(동시수) if 동시수 is not None else None
    작업들 = [
        비동기_작업(작업번호, 대기시간, 제한)
        for 작업번호 in range(작업수)
    ]
    return list(await asyncio.gather(*작업들))


def 비동기_처리(
    작업수: int, 대기시간: float, 동시수: int | None = None
) -> list[int]:
    """이벤트 루프에서 모든 I/O 대기 작업을 동시에 처리한다."""
    return asyncio.run(비동기_처리_내부(작업수, 대기시간, 동시수))


def 측정(함수, *인자) -> tuple[float, list[int]]:
    시작 = time.perf_counter()
    결과 = 함수(*인자)
    경과시간 = time.perf_counter() - 시작
    return 경과시간, 결과


def 인자_읽기() -> argparse.Namespace:
    파서 = argparse.ArgumentParser(
        description="I/O 대기 작업의 처리 방식을 비교합니다."
    )
    파서.add_argument("--작업수", type=int, default=24)
    파서.add_argument("--대기시간", type=float, default=0.1)
    파서.add_argument("--스레드수", type=int, default=6)
    파서.add_argument("--반복수", type=int, default=5)
    return 파서.parse_args()


def 실행() -> None:
    인자 = 인자_읽기()
    방식들 = {
        "순차 처리": lambda: 순차_처리(인자.작업수, 인자.대기시간),
        "스레드풀 처리": lambda: 스레드풀_처리(
            인자.작업수, 인자.대기시간, 인자.스레드수
        ),
        "비동기 처리(동시 6개)": lambda: 비동기_처리(
            인자.작업수, 인자.대기시간, 인자.스레드수
        ),
        "비동기 처리(제한 없음)": lambda: 비동기_처리(
            인자.작업수, 인자.대기시간
        ),
    }

    print(
        f"작업 {인자.작업수}개 · 작업당 대기 {인자.대기시간}초 · "
        f"스레드 {인자.스레드수}개 · {인자.반복수}회 측정"
    )
    print()

    for 이름, 함수 in 방식들.items():
        측정값 = []
        마지막_결과 = None
        for _ in range(인자.반복수):
            경과시간, 마지막_결과 = 측정(함수)
            측정값.append(경과시간)

        예상_결과 = list(range(인자.작업수))
        if 마지막_결과 != 예상_결과:
            raise RuntimeError(f"{이름}의 결과가 올바르지 않습니다.")

        print(
            f"{이름:12} "
            f"최솟값 {min(측정값):.4f}초 · "
            f"중앙값 {statistics.median(측정값):.4f}초 · "
            f"최댓값 {max(측정값):.4f}초"
        )


if __name__ == "__main__":
    실행()
