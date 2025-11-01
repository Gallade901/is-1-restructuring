package main.back.person.controller;

import jakarta.annotation.PreDestroy;
import jakarta.ejb.Singleton;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import main.back.coordinates.model.Coordinates;
import main.back.location.model.Location;
import main.back.person.dto.PersonDtoRequest;
import main.back.person.dto.PersonDtoRequestEdit;
import main.back.person.dto.PersonDtoResponse;
import main.back.person.model.Person;
import main.back.user.model.User;

import java.util.ArrayList;
import java.util.List;

//@Singleton
@ApplicationScoped
@Path("/person")
public class PersonController {
    private final EntityManagerFactory emf = Persistence.createEntityManagerFactory("myDb");
    private final EntityManager em = emf.createEntityManager();
    private final EntityTransaction transaction = em.getTransaction();
    PersonWebSocketEndpoint personWebSocket = new PersonWebSocketEndpoint();

    @PreDestroy
    public void close() {
        if (emf != null && emf.isOpen()) {
            emf.close();
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response addPerson(@Valid PersonDtoRequest personDtoRequest) {
        try {
            transaction.begin();
            String login = personDtoRequest.getLogin();
            User user = em.createQuery("SELECT u FROM User u WHERE u.login = :login", User.class)
                    .setParameter("login", login)
                    .getSingleResult();

            Coordinates coordinates;
            Location location;
            if (personDtoRequest.getCoordinatesId().equals(0)) {
                List<Person> personList = new ArrayList<>();
                coordinates = new Coordinates(personDtoRequest.getCoordinateX(), personDtoRequest.getCoordinateY(), user, personList);
                em.persist(coordinates);
                em.flush();
            } else {
                coordinates = em.find(Coordinates.class, personDtoRequest.getCoordinatesId());
            }

            // Обработка локации
            if (personDtoRequest.getLocationId().equals(0)) {
                List<Person> personList = new ArrayList<>();
                location = new Location(personDtoRequest.getLocationX(), personDtoRequest.getLocationY(),
                        personDtoRequest.getLocationZ(), user, personList);
                em.persist(location);
                em.flush();
            } else {
                location = em.find(Location.class, personDtoRequest.getLocationId());
            }

            // Создание Person
            Person person = new Person(
                    personDtoRequest.getName(),
                    coordinates,
                    personDtoRequest.getEyeColor(),
                    personDtoRequest.getHairColor(),
                    location,
                    personDtoRequest.getHeight(),
                    personDtoRequest.getBirthday(),
                    personDtoRequest.getWeight(),
                    personDtoRequest.getNationality(),
                    user
            );

            em.persist(person);
            // Обновление связей
            coordinates.getPeople().add(person);
            em.merge(coordinates);

            location.getPeople().add(person);
            em.merge(location);

            transaction.commit();
            personWebSocket.onMessage("");
            return Response.ok("Person добавлен").build();
        } catch (Exception e) {
            e.printStackTrace();
            if (transaction.isActive()) {
                transaction.rollback();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(e.getMessage() + "Ошибка при добавлении Person").build();
        }
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPersons() {
        try {
            transaction.begin();
            List<Person> persons = em.createQuery("SELECT p FROM Person p", Person.class)
                    .getResultList();
            List<PersonDtoResponse> personsResponse = new ArrayList<>();

            for (Person p : persons) {
                Coordinates coordinates = p.getCoordinates();
                Location location = p.getLocation();

                PersonDtoResponse personDtoResponse = new PersonDtoResponse(
                        p.getId(),
                        p.getName(),
                        coordinates.getX(),
                        coordinates.getY(),
                        location.getX(),
                        location.getY(),
                        location.getZ(),
                        p.getCreationDate(),
                        p.getEyeColor(),
                        p.getHairColor(),
                        p.getHeight(),
                        p.getBirthday(),
                        p.getWeight(),
                        p.getNationality(),
                        p.getUser().getLogin()
                );
                personsResponse.add(personDtoResponse);
            }
            transaction.commit();
            return Response.ok(personsResponse).build();
        } catch (Exception e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Ошибка при получении persons").build();
        }
    }

    @DELETE
    @Path("/{id}")
    public Response deletePerson(@PathParam("id") Long id) {
        try {
            transaction.begin();
            Person person = em.find(Person.class, id);
            if (person != null) {
                em.remove(person);
            }
            transaction.commit();
            personWebSocket.onMessage("");
            return Response.ok().build();
        } catch (Exception e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            return Response.serverError().build();
        }
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response updatePerson(@Valid PersonDtoRequestEdit personDtoRequestEdit) {
        try {
            transaction.begin();
            String login = personDtoRequestEdit.getOwner();
            User user = em.createQuery("SELECT u FROM User u WHERE u.login = :login", User.class)
                    .setParameter("login", login)
                    .getSingleResult();

            Person existingPerson = em.find(Person.class, personDtoRequestEdit.getId());

            if (existingPerson == null) {
                return Response.status(Response.Status.NOT_FOUND)
                        .entity("Person not found").build();
            }

            // Обновление основных полей
            existingPerson.setName(personDtoRequestEdit.getName());
            existingPerson.setEyeColor(personDtoRequestEdit.getEyeColor());
            existingPerson.setHairColor(personDtoRequestEdit.getHairColor());
            existingPerson.setHeight(personDtoRequestEdit.getHeight());
            existingPerson.setBirthday(personDtoRequestEdit.getBirthday());
            existingPerson.setWeight(personDtoRequestEdit.getWeight());
            existingPerson.setNationality(personDtoRequestEdit.getNationality());

            // Обработка координат
            Coordinates coordinates;
            if (personDtoRequestEdit.getCoordinatesId().equals(0)) {
                List<Person> personList = new ArrayList<>();
                coordinates = new Coordinates(personDtoRequestEdit.getCoordinateX(), personDtoRequestEdit.getCoordinateY(), user, personList);
                em.persist(coordinates);
            } else {
                coordinates = em.find(Coordinates.class, personDtoRequestEdit.getCoordinatesId());
            }

            // Обработка локации
            Location location;
            if (personDtoRequestEdit.getLocationId().equals(0)) {
                List<Person> personList = new ArrayList<>();
                location = new Location(personDtoRequestEdit.getLocationX(), personDtoRequestEdit.getLocationY(),
                        personDtoRequestEdit.getLocationZ(), user, personList);
                em.persist(location);
            } else {
                location = em.find(Location.class, personDtoRequestEdit.getLocationId());
            }

            existingPerson.setCoordinates(coordinates);
            existingPerson.setLocation(location);

            em.merge(existingPerson);
            transaction.commit();
            personWebSocket.onMessage("");
            return Response.ok("Person изменен").build();
        } catch (Exception e) {
            if (transaction.isActive()) {
                transaction.rollback();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Ошибка при обновлении Person").build();
        }
    }

    @GET
    @Path("/getId")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getPersonId(@QueryParam("id") Long id) {
        try {
            Person p = em.find(Person.class, id);
            if (p == null) {
                return Response.status(Response.Status.NOT_FOUND).entity("Person not found").build();
            }

            Coordinates coordinates = p.getCoordinates();
            Location location = p.getLocation();

            PersonDtoResponse personDtoResponse = new PersonDtoResponse(
                    p.getId(),
                    p.getName(),
                    coordinates.getX(),
                    coordinates.getY(),
                    location.getX(),
                    location.getY(),
                    location.getZ(),
                    p.getCreationDate(),
                    p.getEyeColor(),
                    p.getHairColor(),
                    p.getHeight(),
                    p.getBirthday(),
                    p.getWeight(),
                    p.getNationality(),
                    p.getUser().getLogin()
            );
            return Response.ok(personDtoResponse).build();
        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity("Ошибка при получении Person").build();
        }
    }
}