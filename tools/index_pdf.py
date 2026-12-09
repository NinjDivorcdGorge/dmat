import hashlib
import json
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main(source):
    raw = subprocess.check_output(
        ["pdftotext", "-bbox-layout", "-enc", "UTF-8", str(source), "-"]
    )
    root = ET.fromstring(raw)
    pages = {}
    for i, page in enumerate(root.findall(".//{*}page"), 1):
        height = float(page.get("height"))
        lines = [
            (
                " ".join(word.text or "" for word in line.findall("{*}word")),
                float(line.get("yMin")) / height,
                float(line.get("yMax")) / height,
            )
            for line in page.findall(".//{*}line")
        ]
        pages[i] = sorted(lines, key=lambda line: line[1])

    def matches(page, pattern):
        return [line for line in pages[page] if re.fullmatch(pattern, line[0])]

    def anchor(page, pattern):
        results = matches(page, pattern)
        if len(results) != 1:
            raise ValueError((page, pattern, results))
        return page, results[0][1]

    def footer(page):
        return min((top for line, top, _ in pages[page]
                    if top > .91 and "Preparatory Materials for Test Takers" in line),
                   default=.955) - .004

    def body_bottom(page):
        boundary = footer(page)
        return min(boundary, max(bottom for _, _, bottom in pages[page] if bottom < boundary) + .018)

    def clip(page, top, bottom):
        if bottom <= top:
            raise ValueError((page, top, bottom))
        spoken_text = " ".join(line for line, y, _ in pages[page] if top <= y < bottom)
        return [page, .090, round(top, 4), .912, round(bottom, 4), spoken_text]

    def spans(start, end=None, pad=.008, image=False):
        page, y = start
        if end is not None and end[0] == page:
            return [clip(page, max(.04, y - pad), end[1] - .010)]
        last_page = page if end is None else end[0] - 1
        result = [
            clip(
                p, max(.04, y - pad) if p == page else .075,
                footer(p) if image or p != last_page else body_bottom(p)
            )
            for p in range(page, last_page + 1)
        ]
        if end is not None and end[0] in (16, 30, 43, 55):
            result.append(clip(end[0], .112, end[1] - .010))
        return result

    questions = []

    def add(course, topic, stem, answer, prompt, solution, input_type="choice",
            options=4, variables=None, passage=None):
        questions.append({
            "id": f"pdf-{course.lower()}-{len(questions) + 1}",
            "course": course, "topic": topic, "set": stem, "correct": answer,
            "prompt": prompt, "solution": solution, "input": input_type,
            "options": options, "variables": variables or [], "passage": passage or [],
        })

    academic = [
        ("Vectors", 34, 35, 37, 38, 39, "ACBBABDA"),
        ("Fluid mechanics", 40, 42, 45, 46, 47, "DBBABA"),
        ("Inventory planning", 48, 49, 50, 51, 52, "AABBDAB"),
        ("Social science research", 53, 54, 55, 56, 56, "CBACAA"),
    ]
    for index, (topic, passage, first, last, key_start, key_end, answers) in enumerate(academic, 1):
        passage_clips = spans(anchor(passage, rf"Exercise {index}"), (first, 0), image=True)
        prompts = numbered(pages, first, last, r"Question (\d+)")
        solutions = numbered(pages, key_start, key_end, r"Question (\d+)")
        assert len(prompts) == len(solutions) == len(answers)
        for offset, answer in enumerate(answers):
            p_stop = prompts[offset + 1] if offset + 1 < len(prompts) else None
            s_stop = solutions[offset + 1] if offset + 1 < len(solutions) else None
            add("GENERAL", topic, f"Exercise {index}", [answer],
                spans(prompts[offset], p_stop, image=True), spans(solutions[offset], s_stop),
                passage=passage_clips)

    for course, topic, example_specs, prompts_range, solutions_range, answers, input_type, options in [
        ("FIGURES", "Figure Sequences",
         [(7, "Example Task", "Solution", ["A", "A"], [])],
         (9, 12), (13, 16), ["AB", "CB", "BB", "AC", "CC", "BA"], "sequence", 3),
        ("MATH", "Math Equations",
         [(17, "Example 1", "Solution of Example 1", ["4"], ["A"]),
          (17, "Example 2", "Solution of Example 2", ["4", "8"], ["A", "B"])],
         (18, 19), (20, 22), [[7, 10], [8, 16], [6, 16, 2], [6, 12, 18],
                              [5, 1, 10, 12], [11, 5, 2, 10]], "number", 0),
        ("LATIN", "Latin Squares",
         [(24, "Example 1", "Solution of Example 1", ["B"], []),
          (24, "Example 2", "Solution of Example 2", ["D"], [])],
         (25, 27), (28, 32), "CDDBDE", "choice", 5),
    ]:
        for i, (page, prompt, solution, answer, variables) in enumerate(example_specs):
            following = anchor(example_specs[i + 1][0], example_specs[i + 1][1]) if i + 1 < len(example_specs) else None
            if following is None:
                text = "Rules" if course == "FIGURES" else r"In the exam you have .*"
                candidates = [line for line in pages[page] if re.fullmatch(text, line[0])]
                if candidates:
                    following = page, candidates[0][1]
            solution_start = anchor(page, solution)
            add(course, topic, f"Example {i + 1}", answer,
                spans(anchor(page, prompt), solution_start),
                spans(solution_start, following), input_type, options, variables)
        prompts = numbered(pages, *prompts_range, r"Exercise (\d+) [–-] Difficulty: (?:low|medium|high)")
        solutions = numbered(pages, *solutions_range, r"Solution [–-] Exercise (\d+)")
        assert len(prompts) == len(solutions) == len(answers) == 6
        for i, answer in enumerate(answers):
            p_stop = prompts[i + 1] if i + 1 < len(prompts) else None
            s_stop = solutions[i + 1] if i + 1 < len(solutions) else None
            add(course, topic, f"Exercise {i + 1}", [str(a) for a in answer],
                spans(prompts[i], p_stop, image=course != "MATH"), spans(solutions[i], s_stop),
                input_type, options, list("ABCD"[:len(answer)]) if course == "MATH" else [])

    assert len(pages) == 57 and len(questions) == 50
    path = Path(__file__).resolve().parents[1] / "app/src/main/assets"
    path.mkdir(parents=True, exist_ok=True)
    bundled_pdf = path / "dmat-prep.pdf"
    if source.resolve() != bundled_pdf:
        shutil.copyfile(source, bundled_pdf)
    manifest = {"sha256": hashlib.sha256(source.read_bytes()).hexdigest(), "questions": questions}
    (path / "pdf-bank.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")


def numbered(pages, first, last, pattern):
    output = {}
    for page in range(first, last + 1):
        for line, top, _ in pages[page]:
            match = re.fullmatch(pattern, line)
            if match:
                number = int(match[1])
                if number in output:
                    raise ValueError(f"Duplicate anchor for number {number} on page {page}")
                output[number] = (page, top)
    return [output[number] for number in range(1, len(output) + 1)]


if __name__ == "__main__":
    main(Path(sys.argv[1]))
