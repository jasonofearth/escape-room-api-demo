This project contains the quick and dirty design for a set of rest endpoints used for reserving, 
confirming, and unbooking a slot in an escape room.

### Run Commands
To run you will require `docker`. After cloning the repository run 
`docker compose up --build`. This should set a docker container up and running on port 8080 from
there you can access the rest endpoints commands such as:
* `curl http://localhost:8080/api/slots/1/book?user_id=2`
* `http://localhost:8080/api/slots/1/unbook?user_id=2`
* `http://localhost:8080/api/slots/1/confirm?user_id=2`

Should function as expected from the spec. Note that `user_id` is not configured and is only used for 
comparing booking to the person who is attempting to book, so any `int` value will do. Slots are pre-generated
within the sqllite set up there are 10 slots available.



### Notes on Implementation:
1. This design uses vertx to create the rest endpoints, it is backed by a sqllite database. Sqllite is good
    for quick and dirty, it's small and light-weight, but not what I would use for a full implementation.
1. To handle the race condition of simultaneous bookings I went with a very simplified mechanism that won't 
    scale particularly well. Sqllite does table locking on updates, so I can guarantee only one update occurs
    at a time. Unfortunately this means that scaling this way is not recommended because you block all db
    traffic. There are a number of better solutions to this problem. Row locking (which sql lite does not have),
    or an advisory lock, or atomic read/writes could all be solutions one might use for a more robust concurrency
    solve.
1. I hadn't used vertx before, it was something that came up in another interview that seemed to pair well
    with kotlin and ease of creation. The messing around with that was somewhat out of the bounds of your
    recommended coding time. I did not use your suggested template because I have had troubling interactions 
    with ORMs falling over at scale. I realize that doesn't affect us here, but I'm just averse to using anything
    that accesses a database without showing me the query. ORMs are notorious for being flippant with db
    resources. Also, this was a chance to flex small project generation skills and use kotlin which I'm very 
    familiar with.
1. I set up docker and docker compose scaffolding so that I could deploy this on my home server and make
    it available. You can access it with the curl patterns above at http://escape.digital-iroh.us
1. I did use Claude Code to set up the initial scaffolding as well as to create the tests you see including
    the concurrency test. I also collaborated when I ran into errors, much in the same way I'd use Stack Overflow

### Limitations and Fixes I'd Implement
1. Sqllite is not useful for production databases, replace with something more robust
2. The MainVerticle contains too much code, each of the endpoints can be broken out to allow for expansion
3. Using incremental ids isn't scalable should switch to UUID
4. The room repository currently contains both rooms and slots. Those should be split into separate repositories.

### Expansion plans
This implementation was done at a faster pace than I normally prefer for setting up new projects for long
term success. Having done my fair share of diving into old crusty code I know the best way to create a 
robust system that lasts for years is to start with a good foundation. This includes thinking deeply about
even trivial interactions like how slots are created. In the cursory time I took to design, I decided against
implementing a mechanism for slot generation and instead assume that slots will be created by a separate 
system. That system will know more about the timing of the rooms, business hours, staffing hours, holidays etc.
The user system I also left vague only connecting by user_id. It's assumed there will be an expansive user
system that also hooks into billing, sales, etc. 