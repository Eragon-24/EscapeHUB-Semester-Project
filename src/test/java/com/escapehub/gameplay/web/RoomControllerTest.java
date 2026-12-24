package com.escapehub.gameplay.web;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.view.InternalResourceViewResolver;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class RoomControllerTest {

    @Test
    void shouldDisplayRoomWithNameDescriptionAndSelectableObject() throws Exception {
        final InternalResourceViewResolver viewResolver = new InternalResourceViewResolver();
        viewResolver.setPrefix("/templates/");
        viewResolver.setSuffix(".html");

        final RoomController controller = new RoomController();
        final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers(viewResolver)
                .build();

        mockMvc.perform(get("/room"))
                .andExpect(status().isOk())
                .andExpect(view().name("room"))
                .andExpect(model().attribute("roomName", "Εγκαταλελειμμένο Εργαστήριο"))
                .andExpect(model().attributeExists("roomDescription"))
                .andExpect(model().attribute("objectId", "lab-notebook"))
                .andExpect(model().attribute("objectName", "Παλιό Σημειωματάριο Ερευνών"))
                .andExpect(model().attributeExists("objectClue"));
    }

    @Test
    void shouldDisplayFinalRoomWithoutAddingPuzzleObjects() throws Exception {
        final InternalResourceViewResolver viewResolver = new InternalResourceViewResolver();
        viewResolver.setPrefix("/templates/");
        viewResolver.setSuffix(".html");

        final RoomController controller = new RoomController();
        final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers(viewResolver)
                .build();

        mockMvc.perform(get("/final-room"))
                .andExpect(status().isOk())
                .andExpect(view().name("final-room"))
                .andExpect(model().attribute("roomName", "Τελικό Δωμάτιο"))
                .andExpect(model().attributeExists("roomDescription"));
    }

    @Test
    void shouldDisplayRightRoom() throws Exception {
        final InternalResourceViewResolver viewResolver = new InternalResourceViewResolver();
        viewResolver.setPrefix("/templates/");
        viewResolver.setSuffix(".html");

        final RoomController controller = new RoomController();
        final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers(viewResolver)
                .build();

        mockMvc.perform(get("/right-room"))
                .andExpect(status().isOk())
                .andExpect(view().name("right-room"))
                .andExpect(model().attribute("roomName", "Δεξιός Θάλαμος"))
                .andExpect(model().attributeExists("roomDescription"));
    }

    @Test
    void shouldDisplayLeftRoom() throws Exception {
        final InternalResourceViewResolver viewResolver = new InternalResourceViewResolver();
        viewResolver.setPrefix("/templates/");
        viewResolver.setSuffix(".html");

        final RoomController controller = new RoomController();
        final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers(viewResolver)
                .build();

        mockMvc.perform(get("/left-room"))
                .andExpect(status().isOk())
                .andExpect(view().name("left-room"))
                .andExpect(model().attribute("roomName", "Αριστερός Θάλαμος"))
                .andExpect(model().attributeExists("roomDescription"));
    }
}