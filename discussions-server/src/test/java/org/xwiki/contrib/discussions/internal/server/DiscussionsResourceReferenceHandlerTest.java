/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.xwiki.contrib.discussions.internal.server;

import java.util.Optional;

import javax.inject.Provider;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.xwiki.container.Container;
import org.xwiki.container.servlet.ServletRequest;
import org.xwiki.container.servlet.ServletResponse;
import org.xwiki.contrib.discussions.DiscussionReferencesResolver;
import org.xwiki.contrib.discussions.MessageService;
import org.xwiki.contrib.discussions.domain.Message;
import org.xwiki.contrib.discussions.domain.references.MessageReference;
import org.xwiki.contrib.discussions.internal.DiscussionsActionType;
import org.xwiki.contrib.discussions.internal.DiscussionsEntityType;
import org.xwiki.contrib.discussions.internal.DiscussionsResourceReference;
import org.xwiki.csrf.CSRFToken;
import org.xwiki.resource.ResourceReferenceHandlerChain;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.XWikiContext;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test of {@link DiscussionsResourceReferenceHandler}.
 *
 * @version $Id$
 */
@ComponentTest
class DiscussionsResourceReferenceHandlerTest
{
    private static final String FORM_TOKEN = "token";

    private static final String SERIALIZED_MESSAGE_REFERENCE = "hint:message";

    private static final String ORIGINAL_URL = "/xwiki/bin/view/Main/";

    private static final MessageReference MESSAGE_REFERENCE = new MessageReference("hint", "message");

    private static final DiscussionsResourceReference DELETE_MESSAGE =
        new DiscussionsResourceReference(DiscussionsActionType.DELETE, DiscussionsEntityType.MESSAGE);

    @InjectMockComponents
    private DiscussionsResourceReferenceHandler handler;

    @MockComponent
    private MessageService messageService;

    @MockComponent
    private Container container;

    @MockComponent
    private CSRFToken csrfToken;

    @MockComponent
    private DiscussionReferencesResolver discussionReferencesResolver;

    @MockComponent
    private Provider<XWikiContext> contextProvider;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @Mock
    private ResourceReferenceHandlerChain chain;

    @Mock
    private Message message;

    @BeforeEach
    void setUp()
    {
        ServletRequest servletRequest = mock(ServletRequest.class);
        when(servletRequest.getHttpServletRequest()).thenReturn(this.request);
        when(this.container.getRequest()).thenReturn(servletRequest);
        ServletResponse servletResponse = mock(ServletResponse.class);
        when(servletResponse.getHttpServletResponse()).thenReturn(this.response);
        when(this.container.getResponse()).thenReturn(servletResponse);
        when(this.contextProvider.get()).thenReturn(mock(XWikiContext.class));

        when(this.request.getParameter("form_token")).thenReturn(FORM_TOKEN);
        when(this.csrfToken.isTokenValid(FORM_TOKEN)).thenReturn(true);
        when(this.request.getParameter("reference")).thenReturn(SERIALIZED_MESSAGE_REFERENCE);
        when(this.request.getParameter("originalURL")).thenReturn(ORIGINAL_URL);
        when(this.discussionReferencesResolver.resolve(SERIALIZED_MESSAGE_REFERENCE, MessageReference.class))
            .thenReturn(MESSAGE_REFERENCE);
    }

    @Test
    void deleteMessageAllowed() throws Exception
    {
        when(this.messageService.getByReference(MESSAGE_REFERENCE)).thenReturn(Optional.of(this.message));
        when(this.messageService.canDelete(this.message)).thenReturn(true);

        this.handler.handle(DELETE_MESSAGE, this.chain);

        verify(this.messageService).delete(MESSAGE_REFERENCE);
        verify(this.response).sendRedirect(ORIGINAL_URL);
        verify(this.response, never()).sendError(anyInt(), anyString());
    }

    @Test
    void deleteMessageNotAllowed() throws Exception
    {
        when(this.messageService.getByReference(MESSAGE_REFERENCE)).thenReturn(Optional.of(this.message));
        when(this.messageService.canDelete(this.message)).thenReturn(false);

        this.handler.handle(DELETE_MESSAGE, this.chain);

        verify(this.messageService, never()).delete(any());
        verify(this.response).sendError(HttpServletResponse.SC_FORBIDDEN,
            "You are not allowed to delete this message.");
        verify(this.response, never()).sendRedirect(anyString());
    }

    @Test
    void deleteMissingMessage() throws Exception
    {
        when(this.messageService.getByReference(MESSAGE_REFERENCE)).thenReturn(Optional.empty());

        this.handler.handle(DELETE_MESSAGE, this.chain);

        verify(this.messageService, never()).delete(any());
        verify(this.response).sendError(HttpServletResponse.SC_FORBIDDEN,
            "You are not allowed to delete this message.");
        verify(this.response, never()).sendRedirect(anyString());
    }

    @Test
    void deleteMessageInvalidToken() throws Exception
    {
        when(this.csrfToken.isTokenValid(FORM_TOKEN)).thenReturn(false);

        this.handler.handle(DELETE_MESSAGE, this.chain);

        verify(this.messageService, never()).delete(any());
        verify(this.response).sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid CSRF token.");
    }
}
