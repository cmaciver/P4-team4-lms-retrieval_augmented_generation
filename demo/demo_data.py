"""Fills the LMS through the gateway, the way real users would, so every service agrees."""
import json, os, sys, time, urllib.error, urllib.request

GW = os.environ.get("GATEWAY", "http://localhost:8080")
PASSWORD = "Password123"
SERVICES = ["identity", "catalog", "content", "enrollment", "review", "notification"]


def call(method, path, token=None, body=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(GW + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=20) as r:
            status, text = r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        status, text = e.code, e.read().decode()
    except (urllib.error.URLError, OSError) as e:
        return 0, str(e)
    try:
        return status, json.loads(text) if text else None
    except ValueError:
        return status, text


def must(method, path, token=None, body=None, wait=45, until=None):
    """Repeats while Kafka or the rate limit catches up, then gives up with the reason."""
    end = time.time() + wait
    while True:
        status, out = call(method, path, token, body)
        if 200 <= status < 300 and (until is None or until(out)):
            return out
        retry = status in (0, 403, 404, 429, 503) or 200 <= status < 300
        if status == 429:
            end = max(end, time.time() + 65)
            time.sleep(5)
        if not retry or time.time() > end:
            sys.exit(f"STOPPED: {method} {path} gave {status}: {str(out)[:300]}\n"
                     "Run 'demo/demo.sh clear' and then 'demo/demo.sh start' to try again.")
        time.sleep(1)


def ready():
    # Twice in a row: the gateway's list of services settles a little after the containers are healthy.
    end, good = time.time() + 120, 0
    while good < 2:
        good = good + 1 if all(call("GET", f"/docs/{s}")[0] == 200 for s in SERVICES) else 0
        if time.time() > end:
            sys.exit("The gateway can't reach every service yet. Wait a minute and try again.")
        time.sleep(1)


def try_login(email, password):
    status, out = call("POST", "/api/v1/auth/login", None, {"email": email, "password": password})
    return out["accessToken"] if status == 200 else None


def login(email, password=PASSWORD):
    return must("POST", "/api/v1/auth/login", None, {"email": email, "password": password})["accessToken"]


def admin():
    return login(os.environ["ADMIN_EMAIL"], os.environ["ADMIN_PASSWORD"])


def text(title, content, minutes=5, required=True):
    return {"title": title, "type": "TEXT", "contentText": content, "durationMinutes": minutes, "required": required}


def extra(kind, title, url, minutes=10):
    """Optional, so it doesn't count toward progress. kind is VIDEO, DOCUMENT (a PDF) or LINK.
    The site's lesson editor won't save a course while any lesson has no duration."""
    return {"title": title, "type": kind, "resourceUrl": url, "durationMinutes": minutes, "required": False}


def question(ask, right, *wrong):
    return {"text": ask, "options": [{"text": right, "correct": True}] + [{"text": w, "correct": False} for w in wrong]}


PEOPLE = {
    "tina": ("Tina Torres", "TRAINER"), "omar": ("Omar Okafor", "TRAINER"),
    "leo": ("Leo Martin", "LEARNER"), "maya": ("Maya Patel", "LEARNER"),
    "ben": ("Ben Carter", "LEARNER"), "ana": ("Ana Lopez", "LEARNER"),
    "nina": ("Nina Novak", "LEARNER"),   # deactivated below, so she can't log in
}

COURSES = {
    "java": ("tina", "Java Basics", "Programming", "Variables, classes and collections, from zero.", "PUBLISHED", [
        ("Week 1: First steps", [
            text("What Java is", "Java code is compiled to bytecode, and the JVM runs that bytecode on any machine."),
            text("Variables and types", "Every Java variable has a type, such as int for whole numbers or String for text."),
            extra("VIDEO", "Watch: Java for beginners", "https://www.youtube.com/watch?v=eIrMbAQSU34", 150)]),
        ("Week 2: Objects and collections", [
            text("Classes and objects", "A class is a blueprint. An object is one thing built from that blueprint."),
            text("Lists and maps", "A List keeps items in order. A Map finds a value by its key."),
            extra("DOCUMENT", "PDF: the Java language specification", "https://docs.oracle.com/javase/specs/jls/se21/jls21.pdf"),
            extra("LINK", "Extra reading: official Java tutorials", "https://dev.java/learn/")])]),
    "docker": ("omar", "Docker for Beginners", "Cloud", "Package an app and run it anywhere.", "PUBLISHED", [
        ("Week 1: Containers", [
            text("Images and containers", "An image is a packaged app. A container is a running copy of an image."),
            text("Docker Compose", "Compose starts several containers together from one YAML file."),
            extra("LINK", "Extra reading: Docker guides", "https://docs.docker.com/get-started/")])]),
    "sql": ("omar", "SQL for Analysts", "Data", "Queries, joins and grouping.", "PUBLISHED", [
        ("Week 1: Asking questions of data", [
            text("SELECT and WHERE", "SELECT picks the columns. WHERE keeps only the rows that match a condition."),
            text("Joins", "A join combines rows from two tables that share a value.")])]),
    "kafka": ("tina", "Kafka Deep Dive", "Data", "Topics, partitions and consumers.", "DRAFT", [
        ("Week 1: Events", [
            text("Topics and partitions", "A topic is split into partitions, and order is kept inside each partition.")])]),
    "java8": ("omar", "What's New in Java 8", "Programming", "An older course, replaced by Java Basics.", "ARCHIVED", [
        ("Week 1: Lambdas", [
            text("Lambda expressions", "A lambda is a short way to write a function you can pass around.")])]),
}

QUIZ = {"title": "Java Basics quiz", "description": "Two quick questions.", "passScore": 50, "published": True, "questions": [
    question("What runs Java bytecode?", "The JVM", "The web browser", "The text editor"),
    question("Which one finds a value by its key?", "A Map", "A List", "An int")]}


def load():
    ready()
    if try_login("tina@lms.demo", PASSWORD):
        sys.exit("Demo data is already loaded. Run 'demo/demo.sh clear' first for a fresh start.")
    boss, token, user_id = admin(), {}, {}

    print("Creating people...")
    for key, (name, role) in PEOPLE.items():
        body = {"email": f"{key}@lms.demo", "password": PASSWORD, "fullName": name}
        if role == "TRAINER":
            body["requestedRole"] = role
        made = must("POST", "/api/v1/auth/register", boss if role == "TRAINER" else None, body)
        user_id[key] = made["userId"]
        token[key] = login(f"{key}@lms.demo")

    print("Creating courses and lessons...")
    ids, lessons, modules = {}, {}, {}
    for key, (owner, title, category, about, state, outline) in COURSES.items():
        t = token[owner]
        ids[key] = c = must("POST", "/api/v1/courses", t, {"title": title, "description": about, "category": category})["courseId"]
        lessons[key], modules[key] = [], []
        for module_title, items in outline:
            m = must("POST", f"/api/v1/courses/{c}/modules", t, {"title": module_title})["id"]
            modules[key].append(m)
            for item in items:
                made = must("POST", f"/api/v1/modules/{m}/lessons", t, item)
                if item["required"]:
                    lessons[key].append(made["id"])
        if state != "DRAFT":
            must("PATCH", f"/api/v1/courses/{c}/publish", t)
        if state == "ARCHIVED":
            must("PATCH", f"/api/v1/courses/{c}/archive", t)
    quiz = must("POST", f"/api/v1/courses/{ids['java']}/assessments", token["tina"],
                dict(QUIZ, moduleId=modules["java"][-1]))
    right = [{"questionId": q["questionId"], "selectedOptionId": next(o["optionId"] for o in q["options"] if o["correct"])}
             for q in quiz["questions"]]
    wrong = [{"questionId": q["questionId"], "selectedOptionId": next(o["optionId"] for o in q["options"] if not o["correct"])}
             for q in quiz["questions"]]
    must("PATCH", f"/api/v1/assessments/{quiz['assessmentId']}/attempt-limit", token["tina"], {"maxAttempts": 3})

    print("Enrolling learners...")
    joined = [("maya", "java"), ("ben", "java"), ("ana", "java"), ("leo", "java"), ("maya", "docker"), ("ana", "docker"), ("ben", "sql")]
    enrollment = {}
    for who, course in joined:
        enrollment[who, course] = must("POST", f"/api/v1/courses/{ids[course]}/enrollments", token[who])["enrollmentId"]
    for who, course in joined:
        must("GET", f"/api/v1/courses/{ids[course]}/modules", token[who], until=lambda o: o["enrolled"])

    print("Completing lessons and quizzes...")
    done = {"status": "COMPLETED"}
    for who, course, count in [("leo", "java", 2), ("maya", "docker", 1), ("maya", "java", 4), ("ben", "java", 4), ("ana", "java", 4), ("ana", "docker", 2)]:
        for lesson in lessons[course][:count]:
            must("PUT", f"/api/v1/lessons/{lesson}/progress", token[who], done)
    for who, answers in [("maya", right), ("ben", wrong), ("ben", right), ("ana", right)]:   # Ben fails, then passes
        must("POST", f"/api/v1/assessments/{quiz['assessmentId']}/attempts", token[who], {"answers": answers})

    print("Writing reviews...")
    for who, course, stars, words, decision in [
            ("maya", "java", 5, "Clear and well paced.", "APPROVED"),
            ("ben", "java", 4, "Good examples in week 2.", "APPROVED"),
            ("ana", "docker", 1, "Buy cheap watches at my shop!", "REJECTED"),
            ("ana", "java", 4, "I finally understand maps!", None)]:   # stays pending, for an admin to approve live
        review = must("POST", f"/api/v1/enrollments/{enrollment[who, course]}/reviews", token[who], {"rating": stars, "comment": words})
        if decision:
            body = {"decision": decision}
            if decision == "REJECTED":
                body["reason"] = "This is an advert, not a review."
            must("PATCH", f"/api/v1/admin/reviews/{review['reviewId']}/moderation", boss, body)

    must("PATCH", f"/api/v1/admin/users/{user_id['nina']}/status", boss, {"isActive": False})

    # Wait until the events have reached the other services before saying it is ready.
    must("GET", f"/api/v1/courses/{ids['java']}/rating-summary", None, until=lambda o: o["totalReviews"] == 2)
    must("GET", "/api/v1/enrollments", token["leo"], until=lambda o: o["content"][0]["progressPercent"] == 50)
    must("GET", "/api/v1/courses?size=50", None, until=lambda o: any(c["averageRating"] == 4.5 for c in o["content"]))
    must("GET", "/api/v1/admin/reports/summary", boss,
         until=lambda o: o["completedEnrollments"] == 4 and o["totalAttempts"] == 4 and o["pendingModerationCount"] == 1 and o["averageCourseRating"] == 4.5)
    show(boss)


def show(boss):
    courses = must("GET", "/api/v1/courses?size=50")
    print("\nPublished courses:")
    for c in courses["content"]:
        print(f"  {c['courseId']:>3}  {c['title']}")
    if not courses["content"]:
        print("  none")
    print("Admin report:", json.dumps(must("GET", "/api/v1/admin/reports/summary", boss)))
    if try_login("leo@lms.demo", PASSWORD):
        print(f"""
Open http://localhost:3000. Every demo person's password is {PASSWORD}
  tina@lms.demo   trainer   Java Basics, Kafka Deep Dive (still a draft)
  omar@lms.demo   trainer   Docker for Beginners, SQL for Analysts, What's New in Java 8 (archived)
  leo@lms.demo    learner   halfway through Java Basics
  maya@lms.demo   learner   finished Java Basics, halfway through Docker
  ben@lms.demo    learner   finished Java Basics after failing the quiz once, enrolled in SQL
  ana@lms.demo    learner   finished Java Basics (review waits for approval) and Docker (review rejected)
  nina@lms.demo   learner   deactivated, so logging in is refused
  Admin: {os.environ['ADMIN_EMAIL']}, password is ADMIN_PASSWORD in infrastructure/docker/.env""")
    else:
        print("\nNo demo people loaded.")


action = sys.argv[1]
if action == "load":
    load()
elif action == "status":
    ready()
    show(admin())
else:
    ready()
    print("Empty and ready. Run 'demo/demo.sh start' to fill it.")
