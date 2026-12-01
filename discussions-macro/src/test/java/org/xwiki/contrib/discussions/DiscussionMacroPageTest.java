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
package org.xwiki.contrib.discussions;

import java.net.URI;
import java.util.Date;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.bridge.event.DocumentCreatedEvent;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.contrib.discussions.domain.ActorDescriptor;
import org.xwiki.contrib.discussions.domain.Discussion;
import org.xwiki.contrib.discussions.domain.Message;
import org.xwiki.contrib.discussions.domain.MessageContent;
import org.xwiki.contrib.discussions.domain.references.ActorReference;
import org.xwiki.contrib.discussions.domain.references.DiscussionReference;
import org.xwiki.contrib.discussions.domain.references.MessageReference;
import org.xwiki.contrib.discussions.script.DiscussionRightsScriptService;
import org.xwiki.contrib.discussions.script.DiscussionsScriptService;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.observation.EventListener;
import org.xwiki.rendering.RenderingScriptServiceComponentList;
import org.xwiki.rendering.configuration.ExtendedRenderingConfiguration;
import org.xwiki.rendering.internal.macro.wikibridge.DefaultWikiMacroManager;
import org.xwiki.rendering.internal.macro.wikibridge.WikiMacroEventListener;
import org.xwiki.rendering.syntax.Syntax;
import org.xwiki.rendering.wikimacro.internal.DefaultWikiMacro;
import org.xwiki.rendering.wikimacro.internal.DefaultWikiMacroFactory;
import org.xwiki.rendering.wikimacro.internal.DefaultWikiMacroRenderer;
import org.xwiki.script.service.ScriptService;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.page.HTML50ComponentList;
import org.xwiki.test.page.PageTest;
import org.xwiki.test.page.XWikiSyntax21ComponentList;

import com.xpn.xwiki.doc.XWikiDocument;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Page test of {@code Discussions.Code.DiscussionMacro}.
 *
 * @version $Id$
 */
@ComponentList({
    WikiMacroEventListener.class,
    DefaultWikiMacroFactory.class,
    DefaultWikiMacroManager.class,
    DefaultWikiMacro.class,
    org.xwiki.component.wiki.internal.bridge.DefaultContentParser.class,
    DefaultWikiMacroRenderer.class
})
@XWikiSyntax21ComponentList
@HTML50ComponentList
@RenderingScriptServiceComponentList
class DiscussionMacroPageTest extends PageTest
{
    private static final DocumentReference MACRO_REFERENCE =
        new DocumentReference("xwiki", List.of("Discussions", "Code"), "DiscussionMacro");

    private static final String DISCUSSION_REFERENCE = "discussionRef";

    // Needed by the rendering script service.
    @MockComponent
    private ExtendedRenderingConfiguration extendedRenderingConfiguration;

    private DiscussionsScriptService discussionsScriptService;

    private DiscussionRightsScriptService rightsScriptService;

    @BeforeEach
    void setUp() throws Exception
    {
        this.discussionsScriptService = mock(DiscussionsScriptService.class);
        this.componentManager.registerComponent(ScriptService.class, "discussions", this.discussionsScriptService);
        this.rightsScriptService = mock(DiscussionRightsScriptService.class);
        when(this.discussionsScriptService.<ScriptService>get("rights")).thenReturn(this.rightsScriptService);
        when(this.rightsScriptService.canReadDiscussion(DISCUSSION_REFERENCE)).thenReturn(true);
        when(this.discussionsScriptService.getMessagesByDiscussion(any(), anyInt(), anyInt())).thenReturn(List.of());

        // The macro author is allowed to register the macro and to execute scripts.
        when(this.oldcore.getMockAuthorizationManager().hasAccess(any(Right.class), any(), any())).thenReturn(true);
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(any(Right.class))).thenReturn(true);
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(any(Right.class), any())).thenReturn(true);

        // Register the wiki macro, in the same way as when the macro page is saved.
        XWikiDocument macroDocument = loadPage(MACRO_REFERENCE);
        this.componentManager.registerComponent(ComponentManager.class, "wiki", this.componentManager);
        this.componentManager.<EventListener>getInstance(EventListener.class, "wikimacrolistener")
            .onEvent(new DocumentCreatedEvent(), macroDocument, null);
    }

    @Test
    void titleAndDescriptionAreDisplayedAsPlainText() throws Exception
    {
        String title = "Title ==\n\n{{html}}<p id=\"titleHtml\">html</p>{{/html}}\n\n== **Bold**";
        String description = "{{html}}<p id=\"descriptionHtml\">html</p>{{/html}} **Bold**";
        mockDiscussion(title, description);

        Document result = renderDiscussionMacro();

        assertNull(result.getElementById("titleHtml"));
        assertNull(result.getElementById("descriptionHtml"));
        assertNull(result.selectFirst("strong"));
        Element heading = result.selectFirst("h2");
        assertEquals("Title == {{html}}<p id=\"titleHtml\">html</p>{{/html}} == **Bold**", heading.text());
        assertEquals(description, heading.nextElementSibling().text());
    }

    @Test
    void actorNameIsDisplayedAsPlainText() throws Exception
    {
        Discussion discussion = mockDiscussion("Title", null);
        String actorName = "Name]] {{html}}<p id=\"nameHtml\">html</p>{{/html}} **Bold** [[label>>Space.Other";
        mockMessage(discussion, "user", "xwiki:XWiki.attacker", actorName, URI.create("xwiki:XWiki.attacker"));

        Document result = renderDiscussionMacro();

        assertNull(result.getElementById("nameHtml"));
        Element actorLink = result.selectFirst(".box strong a");
        assertEquals(actorName, actorLink.text());
        assertEquals("/xwiki/bin/view/XWiki/attacker", actorLink.attr("href"));
        assertEquals(1, result.select(".box strong").size());
    }

    @Test
    void actorNameWithoutLinkIsDisplayedAsPlainText() throws Exception
    {
        Discussion discussion = mockDiscussion("Title", null);
        String actorName = "{{html}}<p id=\"nameHtml\">html</p>{{/html}} **Bold**";
        mockMessage(discussion, "other", "otherActor", actorName, null);

        Document result = renderDiscussionMacro();

        assertNull(result.getElementById("nameHtml"));
        Element actorNameElement = result.selectFirst(".box strong");
        assertEquals(actorName, actorNameElement.text());
        assertNull(actorNameElement.selectFirst("a"));
    }

    @Test
    void deleteMessageLinkIsEscaped() throws Exception
    {
        // The name of the discussion page, part of the discussion reference, is computed from the discussion title.
        String referenceName =
            "Title\" data-injected=\"1 {{/html}}{{html}}<p id=\"referenceHtml\">html</p>{{/html}}{{html}}-abc";
        Discussion discussion = new Discussion(new DiscussionReference("test", referenceName), "Title", null,
            new Date(), null);
        when(this.discussionsScriptService.getDiscussion(DISCUSSION_REFERENCE)).thenReturn(discussion);
        Message message = mockMessage(discussion, "user", "xwiki:XWiki.attacker", "Attacker",
            URI.create("xwiki:XWiki.attacker"));
        when(this.rightsScriptService.canDeleteMessage(message)).thenReturn(true);
        when(this.discussionsScriptService.serialize(message.getReference())).thenReturn("test:messageRef");

        Document result = renderDiscussionMacro();

        assertNull(result.getElementById("referenceHtml"));
        Element deleteLink = result.selectFirst("a.discussions.message.delete");
        assertEquals(2, deleteLink.attributes().size());
        String deleteURL = StringUtils.substringAfter(deleteLink.attr("href"), "/discussions/delete/Message/");
        assertEquals("discussionRef?discussionReference=discussionRef&reference=test%3AmessageRef",
            StringUtils.substringBefore(deleteURL, "&originalURL="));
    }

    private Discussion mockDiscussion(String title, String description)
    {
        Discussion discussion =
            new Discussion(new DiscussionReference("test", DISCUSSION_REFERENCE), title, description, new Date(), null);
        when(this.discussionsScriptService.getDiscussion(DISCUSSION_REFERENCE)).thenReturn(discussion);
        return discussion;
    }

    private Message mockMessage(Discussion discussion, String actorType, String actorReference, String actorName,
        URI actorLink)
    {
        ActorReference messageActorReference = new ActorReference(actorType, actorReference);
        Message message = new Message(new MessageReference("test", "messageRef"),
            new MessageContent("content", Syntax.XWIKI_2_1), messageActorReference, new Date(), new Date(),
            discussion);
        when(this.discussionsScriptService.getMessagesByDiscussion(any(), anyInt(), anyInt()))
            .thenReturn(List.of(message));
        when(this.discussionsScriptService.countMessagesByDiscussion(discussion)).thenReturn(1L);
        ActorDescriptor actorDescriptor = new ActorDescriptor();
        actorDescriptor.setName(actorName);
        actorDescriptor.setLink(actorLink);
        when(this.discussionsScriptService.getActorDescriptor(messageActorReference)).thenReturn(actorDescriptor);
        return message;
    }

    private Document renderDiscussionMacro() throws Exception
    {
        XWikiDocument document =
            this.xwiki.getDocument(new DocumentReference("xwiki", "Space", "Page"), this.context);
        document.setSyntax(Syntax.XWIKI_2_1);
        document.setContent(String.format("{{discussion reference=\"%s\" namespace=\"test\" type=\"test\"/}}",
            DISCUSSION_REFERENCE));
        this.xwiki.saveDocument(document, this.context);
        this.context.setDoc(document);

        return renderHTMLPage(document);
    }
}
